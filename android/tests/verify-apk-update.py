"""Read-only ORION APK check. No device, key, account or network is needed."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys

PACKAGE = "org.orion.radar"
SHA256 = r"[0-9a-f]{64}"


def sdk_output(build_tools, tool, *args):
    return subprocess.run(
        [str(build_tools / tool), *map(str, args)], check=True,
        text=True, capture_output=True, timeout=60, encoding="utf-8",
        env={**os.environ, "LC_ALL": "C"},
    ).stdout


def apk_details(build_tools, apk):
    if not apk.is_file():
        raise ValueError("Expected a regular APK file")
    with apk.open("rb") as stream:
        initial_digest = hashlib.file_digest(stream, "sha256").hexdigest()
    cert_report = sdk_output(build_tools, "apksigner", "verify", "--print-certs", apk)
    signers = re.findall(r"^Signer #[0-9]+ certificate SHA-256 digest: (\S+)$",
                         cert_report, re.MULTILINE)
    if len(signers) != 1 or not re.fullmatch(SHA256, signers[0]):
        raise ValueError("Expected exactly one verified APK certificate")
    badging = sdk_output(build_tools, "aapt", "dump", "badging", apk)
    package_lines = [line for line in badging.splitlines() if line.startswith("package:")]
    if len(package_lines) != 1:
        raise ValueError("Expected exactly one package declaration")
    match = re.match(r"package: name='([^']+)' versionCode='([0-9]+)'(?: |$)", package_lines[0])
    if not match or match[1] != PACKAGE:
        raise ValueError("Unexpected APK package or version")
    version = int(match[2])
    if not 1 <= version <= 2100000000:
        raise ValueError("APK version code is outside the release range")
    sdk = re.findall(r"^sdkVersion:'([0-9]+)'$", badging, re.MULTILINE)
    if sdk != ["26"]:
        raise ValueError("APK must declare minimum Android API 26")
    target = re.findall(r"^targetSdkVersion:'([0-9]+)'$", badging, re.MULTILINE)
    if target != ["35"]:
        raise ValueError("APK must declare target Android API 35")
    debug = "application-debuggable" in badging.splitlines()
    with apk.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    if digest != initial_digest:
        raise ValueError("APK changed during SDK verification")
    return dict(package=PACKAGE, version_code=version, min_sdk=26, target_sdk=35, debug=debug,
                apk_sha256=digest, certificate_sha256=signers[0])


def validate_update(previous, candidate, trusted, debug_fixture, expected_version=None):
    if expected_version is not None and candidate["version_code"] != expected_version:
        raise ValueError("Candidate version code is not the expected version")
    if not debug_fixture and not trusted:
        raise ValueError("An independently trusted certificate fingerprint is required")
    if trusted and not re.fullmatch(SHA256, trusted):
        raise ValueError("The trusted fingerprint must be 64 hexadecimal characters")
    if candidate["debug"] != debug_fixture or (previous and previous["debug"] != debug_fixture):
        raise ValueError("APK build type does not match the requested verification mode")
    if trusted and candidate["certificate_sha256"] != trusted:
        raise ValueError("Candidate certificate is not the trusted certificate")
    if previous:
        if candidate["certificate_sha256"] != previous["certificate_sha256"]:
            raise ValueError("Certificates differ; do not uninstall to make the update fit")
        if candidate["version_code"] <= previous["version_code"]:
            raise ValueError("Candidate version code must be strictly higher")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("--previous", type=Path)
    parser.add_argument("--trusted-cert")
    parser.add_argument("--expected-version", type=int)
    parser.add_argument("--debug-fixture", action="store_true")
    parser.add_argument("candidate", type=Path)
    args = parser.parse_args()
    try:
        # Absolute paths also prevent filenames beginning with '-' becoming options.
        build_tools = args.build_tools.resolve(strict=True)
        if args.debug_fixture and not args.previous:
            raise ValueError("Debug fixture mode requires both test APKs")
        previous = apk_details(build_tools, args.previous.resolve(strict=True)) if args.previous else None
        candidate = apk_details(build_tools, args.candidate.resolve(strict=True))
        validate_update(previous, candidate, args.trusted_cert.lower() if args.trusted_cert else None,
                        args.debug_fixture, args.expected_version)
    except (OSError, UnicodeError, subprocess.SubprocessError):
        sys.exit("APK verification refused: cannot read APKs or SDK tools could not verify them")
    except ValueError as exc:
        sys.exit(f"APK verification refused: {exc}")
    print(json.dumps({"candidate": candidate, "previous": previous}, sort_keys=True))


if __name__ == "__main__":
    main()
