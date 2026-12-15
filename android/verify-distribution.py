"""Check a locally signed ORION release against its prepared APK; never publish."""
import argparse
import json
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parent
SHA256 = re.compile(r"[0-9a-f]{64}")


def run_json(*args):
    result = subprocess.run([sys.executable, "-B", *map(str, args)], check=True,
                            capture_output=True, text=True, encoding="utf-8", timeout=120)
    return json.loads(result.stdout)


def verify(build_tools, unsigned, signed, prepared_sha, trusted_cert, version, previous=None):
    if not SHA256.fullmatch(prepared_sha) or not SHA256.fullmatch(trusted_cert):
        raise ValueError("Expected lowercase SHA-256 fingerprints")
    if not 1 <= version <= 2100000000:
        raise ValueError("Invalid expected version")
    build_tools = build_tools.resolve(strict=True)
    unsigned, signed = (p.resolve(strict=True) for p in (unsigned, signed))
    subprocess.run([str(build_tools / "zipalign"), "-c", "-P", "16", "4", str(signed)],
                   check=True, capture_output=True, timeout=60)
    args = [ROOT / "tests/verify-apk-update.py", "--build-tools", build_tools,
            "--trusted-cert", trusted_cert, "--expected-version", str(version)]
    if previous is not None:
        args.extend(["--previous", previous.resolve(strict=True)])
    signature = run_json(*args, signed)
    payload = run_json(ROOT / "verify-release-payload.py", unsigned, signed)
    candidate = signature["candidate"]
    if (payload["status"] != "zip_payload_matches"
            or payload["unsigned_sha256"] != prepared_sha
            or payload["signed_sha256"] != candidate["apk_sha256"]
            or payload["unsigned_sha256"] == payload["signed_sha256"]
            or candidate["version_code"] != version
            or candidate["certificate_sha256"] != trusted_cert
            or candidate["debug"] is not False):
        raise ValueError("Preparation, payload and signature receipts do not agree")
    return {"status": "distribution_checks_passed", "payload": payload,
            "signature": signature, "alignment_verified": True}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("--prepared-sha256", required=True)
    parser.add_argument("--trusted-cert", required=True)
    parser.add_argument("--expected-version", required=True, type=int)
    parser.add_argument("--previous", type=Path)
    parser.add_argument("unsigned", type=Path)
    parser.add_argument("signed", type=Path)
    args = parser.parse_args()
    try:
        receipt = verify(args.build_tools, args.unsigned, args.signed, args.prepared_sha256,
                         args.trusted_cert, args.expected_version, args.previous)
    except (OSError, UnicodeError, subprocess.SubprocessError, ValueError, KeyError, TypeError):
        parser.exit(1, "Distribution refused: alignment, preparation, payload or signature check failed\n")
    print(json.dumps(receipt, sort_keys=True))


if __name__ == "__main__":
    main()
