"""Compare ZIP payloads of a prepared APK and its signed release; never sign."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import zipfile

# Android v1 signatures may add these top-level entries. Existing entries
# are never exempted; v2/v3 signing blocks are outside the ZIP entry list.
V1 = re.compile(r"META-INF/(?:MANIFEST\.MF|[A-Za-z0-9_-]+\.(?:SF|RSA|DSA|EC))", re.ASCII)
MAX_BYTES = 256 * 1024 * 1024
MAX_ENTRIES = 20000


def inventory(path):
    with zipfile.ZipFile(path) as archive:
        entries = archive.infolist()
        if len(entries) > MAX_ENTRIES or sum(e.file_size for e in entries) > MAX_BYTES:
            raise ValueError("APK payload exceeds verification limits")
        result = {}
        for entry in entries:
            name = entry.filename
            if (name in result or name != entry.orig_filename or name.startswith("/")
                    or "\\" in name or any(p in ("", ".", "..") for p in name.rstrip("/").split("/"))
                    or entry.flag_bits & 1):
                raise ValueError("Ambiguous or encrypted ZIP entry")
            with archive.open(entry) as stream:
                digest = hashlib.file_digest(stream, "sha256").hexdigest()
            result[name] = (entry.file_size, entry.compress_type, digest)
        if "AndroidManifest.xml" not in result:
            raise ValueError("Missing Android manifest")
        return result


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def compare(unsigned, signed):
    if not unsigned.is_file() or not signed.is_file() or unsigned.samefile(signed):
        raise ValueError("Provide two distinct regular APK files")
    initial = (digest(unsigned), digest(signed))
    before, after = inventory(unsigned), inventory(signed)
    if any(after.get(name) != value for name, value in before.items()):
        raise ValueError("An original APK entry was removed or changed")
    additions = after.keys() - before.keys()
    if any(not V1.fullmatch(name) for name in additions):
        raise ValueError("Unexpected extra APK entry")
    final = (digest(unsigned), digest(signed))
    if initial != final:
        raise ValueError("APK changed during payload verification")
    return {"status": "zip_payload_matches", "entries_checked": len(before),
            "v1_entries_added": len(additions), "unsigned_sha256": final[0],
            "signed_sha256": final[1]}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("unsigned", type=Path)
    parser.add_argument("signed", type=Path)
    args = parser.parse_args()
    try:
        result = compare(args.unsigned, args.signed)
    except (OSError, ValueError, RuntimeError, zipfile.BadZipFile, NotImplementedError):
        parser.exit(1, "APK payload verification refused: invalid or different ZIP payloads\n")
    print(json.dumps(result, sort_keys=True))


if __name__ == "__main__":
    main()
