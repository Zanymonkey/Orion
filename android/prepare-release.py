"""Build and check an unsigned ORION APK, locally; never sign or upload it."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]


def version_code(value):
    if not re.fullmatch(r"[1-9][0-9]{0,9}", value) or not 6 <= int(value) <= 2100000000:
        raise argparse.ArgumentTypeError("version code must be an integer from 6 to 2100000000")
    return int(value)


def output_path(value, root=ROOT):
    requested = Path(value).expanduser()
    if requested.is_symlink():
        raise ValueError("choose a new .apk path, not a symbolic link")
    path = requested.resolve()
    if path.is_relative_to(root.resolve()) or path.suffix != ".apk" or path.exists():
        raise ValueError("choose a new .apk path outside the ORION checkout")
    if not path.parent.is_dir():
        raise ValueError("output directory must already exist")
    return path


def check_badging(badging, expected):
    packages = [line for line in badging.splitlines() if line.startswith("package:")]
    match = re.match(r"package: name='org\.orion\.radar' versionCode='([0-9]+)'(?: |$)",
                     packages[0]) if len(packages) == 1 else None
    if not match or int(match[1]) != expected:
        raise ValueError("unexpected package or version code")
    if re.findall(r"^sdkVersion:'([0-9]+)'$", badging, re.MULTILINE) != ["26"]:
        raise ValueError("unexpected minimum SDK")
    if "application-debuggable" in badging.splitlines():
        raise ValueError("debuggable APK refused")


def check_source(expected, root=ROOT):
    if not re.fullmatch(r"[0-9a-f]{40}", expected):
        raise ValueError("use the full lowercase Git commit SHA")
    def git(*args):
        return subprocess.check_output(
            ["git", "--no-optional-locks", "-C", str(root), *args],
            text=True, encoding="utf-8", timeout=30,
        )
    if git("rev-parse", "--verify", "HEAD").strip() != expected:
        raise ValueError("checked-out Git commit does not match the requested SHA")
    if git("status", "--porcelain=v1", "--untracked-files=all", "--ignore-submodules=none"):
        raise ValueError("release preparation requires a clean checkout")
    return expected


def publish_unsigned(aligned, target):
    # The temporary directory and target share a filesystem. An exclusive
    # hard link publishes a complete file or fails without overwriting.
    aligned.chmod(0o600)
    with aligned.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    os.link(aligned, target)
    return digest


def prepare(build_tools, version, output, source_commit):
    if type(version) is not int or not 6 <= version <= 2100000000:
        raise ValueError("Invalid release version")
    check_source(source_commit)
    target = output_path(output)
    gradle = shutil.which("gradle")
    if not gradle:
        raise ValueError("Gradle 8.9 is required")
    # No signing configuration, credentials or passwords are passed to Gradle.
    subprocess.run([gradle, "-p", str(ROOT / "android"), ":app:assembleRelease",
                    f"-PorionReleaseVersionCode={version}"], check=True)
    unsigned = ROOT / "android/app/build/outputs/apk/release/app-release-unsigned.apk"
    with tempfile.TemporaryDirectory(dir=target.parent) as tmp:
        aligned = Path(tmp) / "aligned.apk"
        subprocess.run([str(build_tools / "zipalign"), "-P", "16", "4", str(unsigned), str(aligned)], check=True)
        subprocess.run([str(build_tools / "zipalign"), "-c", "-P", "16", "4", str(aligned)], check=True)
        badging = subprocess.check_output([str(build_tools / "aapt"), "dump", "badging", str(aligned)],
                                          text=True, encoding="utf-8", timeout=60)
        check_badging(badging, version)
        check_source(source_commit)
        digest = publish_unsigned(aligned, target)
    print(json.dumps({"status": "unsigned_not_installable", "source_commit": source_commit,
                      "git_status_clean": True, "version_code": version, "unsigned_sha256": digest}))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("--source-commit", required=True)
    parser.add_argument("--version-code", type=version_code, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        prepare(args.build_tools.resolve(strict=True), args.version_code, args.output, args.source_commit)
    except (OSError, UnicodeError, subprocess.SubprocessError) as exc:
        parser.exit(1, f"Unsigned build refused: {type(exc).__name__}\n")
    except ValueError as exc:
        parser.exit(1, f"Unsigned build refused: {exc}\n")


if __name__ == "__main__":
    main()
