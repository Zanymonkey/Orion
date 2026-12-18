"""Check a locally signed ORION release against its prepared APK; never publish."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import runpy
import subprocess
import sys

ROOT = Path(__file__).resolve().parent
SHA256 = re.compile(r"[0-9a-f]{64}")
PREVIEW_7D9913B = {
    "package": "org.orion.radar", "version_code": 1, "min_sdk": 26, "target_sdk": 35, "debug": True,
    "apk_sha256": "c3fb31a12cd05af38c1fc302706beab3bc9c6677f124956813213faaa10abc29",
    "certificate_sha256": "a0bf4699cab6e0fc501d6f4f0ba2643a1d03dfb84507a16251f23a79b5e2497b",
}


def run_json(*args):
    result = subprocess.run([sys.executable, "-B", *map(str, args)], check=True,
                            capture_output=True, text=True, encoding="utf-8", timeout=120)
    return json.loads(result.stdout)


def verified_preview(build_tools, preview):
    # Reuse the production SDK signature, package, manifest and stable-file checks.
    read_details = runpy.run_path(str(ROOT / "tests/verify-apk-update.py"))["apk_details"]
    observed = read_details(build_tools, preview.resolve(strict=True))
    if observed != PREVIEW_7D9913B:
        raise ValueError("The historical preview does not match the pinned APK")
    return observed


def apk_digest(path):
    if not path.is_file():
        raise ValueError("Expected a regular APK file")
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def verify(build_tools, unsigned, signed, prepared_sha, trusted_cert, version, previous=None, legacy_preview=None):
    if not SHA256.fullmatch(prepared_sha) or not SHA256.fullmatch(trusted_cert):
        raise ValueError("Expected lowercase SHA-256 fingerprints")
    if not 5 <= version <= 2100000000:
        raise ValueError("Invalid expected version")
    if trusted_cert == PREVIEW_7D9913B["certificate_sha256"]:
        raise ValueError("The historical debug certificate cannot sign a distribution release")
    if previous is not None and legacy_preview is not None:
        raise ValueError("Use either the previous release or the historical preview")
    build_tools = build_tools.resolve(strict=True)
    unsigned, signed = (p.resolve(strict=True) for p in (unsigned, signed))
    initial = (apk_digest(unsigned), apk_digest(signed))
    if initial[0] != prepared_sha or unsigned.samefile(signed):
        raise ValueError("Expected distinct APKs and matching prepared fingerprint")
    baseline = previous if previous is not None else legacy_preview
    if baseline is not None:
        baseline = baseline.resolve(strict=True)
        baseline_digest = apk_digest(baseline)
        if baseline.samefile(unsigned) or baseline.samefile(signed):
            raise ValueError("Expected a distinct baseline APK")
    subprocess.run([str(build_tools / "zipalign"), "-c", "-P", "16", "4", str(signed)],
                   check=True, capture_output=True, timeout=60)
    args = [ROOT / "tests/verify-apk-update.py", "--build-tools", build_tools,
            "--trusted-cert", trusted_cert, "--expected-version", str(version)]
    if previous is not None:
        args.extend(["--previous", baseline])
    signature = run_json(*args, signed)
    payload = run_json(ROOT / "verify-release-payload.py", unsigned, signed)
    candidate = signature["candidate"]
    if (payload["status"] != "zip_payload_matches"
            or payload["unsigned_sha256"] != prepared_sha
            or payload["signed_sha256"] != initial[1]
            or payload["signed_sha256"] != candidate["apk_sha256"]
            or payload["unsigned_sha256"] == payload["signed_sha256"]
            or candidate["version_code"] != version
            or candidate["certificate_sha256"] != trusted_cert
            or candidate["debug"] is not False):
        raise ValueError("Preparation, payload and signature receipts do not agree")
    previous_receipt = signature["previous"]
    if previous is not None:
        if previous_receipt is None or previous_receipt["apk_sha256"] != baseline_digest:
            raise ValueError("Previous release receipt does not match the baseline APK")
    elif previous_receipt is not None:
        raise ValueError("Unexpected previous release receipt")
    result = {"status": "distribution_checks_passed", "payload": payload,
              "signature": signature, "alignment_verified": True}
    if legacy_preview is not None:
        preview = verified_preview(build_tools, baseline)
        if preview["apk_sha256"] != baseline_digest:
            raise ValueError("Historical preview receipt does not match the baseline APK")
        if candidate["package"] != preview["package"] or candidate["version_code"] <= preview["version_code"]:
            raise ValueError("The candidate package or version does not match the planned handoff")
        result["status"] = "distribution_checks_passed_preview_update_not_supported"
        result["legacy_preview"] = {
            "apk_sha256": preview["apk_sha256"], "certificate_sha256": preview["certificate_sha256"],
            "version_code": preview["version_code"], "apk_update_supported": False,
            "encrypted_positions_export": False, "preserve_existing_installation": True,
        }
    if (apk_digest(unsigned), apk_digest(signed)) != initial:
        raise ValueError("APK changed during distribution verification")
    if baseline is not None and apk_digest(baseline) != baseline_digest:
        raise ValueError("Baseline APK changed during distribution verification")
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("--prepared-sha256", required=True)
    parser.add_argument("--trusted-cert", required=True)
    parser.add_argument("--expected-version", required=True, type=int)
    baseline = parser.add_mutually_exclusive_group()
    baseline.add_argument("--previous", type=Path)
    baseline.add_argument("--legacy-preview", type=Path, help="Compare the exact ORION 7d9913b debug APK")
    parser.add_argument("unsigned", type=Path)
    parser.add_argument("signed", type=Path)
    args = parser.parse_args()
    try:
        receipt = verify(args.build_tools, args.unsigned, args.signed, args.prepared_sha256,
                         args.trusted_cert, args.expected_version, args.previous, args.legacy_preview)
    except (OSError, UnicodeError, subprocess.SubprocessError, ValueError, KeyError, TypeError):
        parser.exit(1, "Distribution refused: alignment, preparation, payload or signature check failed\n")
    print(json.dumps(receipt, sort_keys=True))


if __name__ == "__main__":
    main()
