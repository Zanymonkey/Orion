"""Offline flow checks. No SDK, real key, APK or user data involved."""
import hashlib
import json
from pathlib import Path
import runpy
import subprocess
import sys
import tempfile
from unittest.mock import patch
import zipfile

MODULE = Path(__file__).resolve().parents[1] / "update-mac.py"
SOURCE = "426a02fa1d6785a75d4efd7c560abc042c867d8f"
PREVIOUS = "4095ad1e6e4bc8d71e98faa631167f0576ac97a66cfab687dc517f7dce18b11e"
for case in ("folder", "zip", "apk", "both", "new-cert", "wrong-previous", "missing", "no-key", "bad-hash", "exists"):
    with tempfile.TemporaryDirectory() as directory:
        home = Path(directory)
        downloads = home / "Downloads"
        downloads.mkdir()
        root = downloads / "ORION-8"
        root.mkdir()
        key = home / "Library/Application Support/ORION/signature/orion-release.p12"
        if case != "no-key":
            key.parent.mkdir(mode=0o700, parents=True)
            key.write_bytes(b"synthetic only")
            key.chmod(0o600)
        content = b"unsigned fixture"
        digest = hashlib.sha256(content).hexdigest()
        (root / "source.txt").write_text("d"*40)
        (root / "ORION-8-unsigned.apk").write_bytes(content)
        old = dict(package="org.orion.radar", version_code=7, debug=False,
                   certificate_sha256="b"*64, apk_sha256="a"*64)
        receipt = dict(source_commit=SOURCE, status="distribution_checks_passed", alignment_verified=True,
                       payload=dict(unsigned_sha256=PREVIOUS, signed_sha256="a"*64), signature=dict(candidate=old))
        if case not in ("missing","apk"):
            (downloads / "ORION-7.json").write_text(json.dumps(receipt))
        if case in ("apk","both","wrong-previous"):
            (downloads / "ORION-7.apk").write_bytes(b"fixture")
        (root / "tests").mkdir()
        (root / "tests/verify-apk-update.py").write_text("def apk_details(sdk, path): return "
            + repr(dict(old, version_code=6) if case == "wrong-previous" else old))
        for filename in ("verify-distribution.py","verify-release-payload.py"):
            (root / filename).write_bytes(b"")
        if case == "zip":
            path = root.with_suffix(".zip")
            with zipfile.ZipFile(path, "w") as archive:
                for file in root.rglob("*"):
                    if file.is_file():
                        archive.write(file, file.relative_to(root))
            root = path
        app = downloads / "ORION-8.apk"
        if case == "exists":
            app.write_bytes(b"do not replace")
        script = runpy.run_path(str(MODULE))
        ns = script["launch"].__globals__
        ns["ROOT"] = root
        ns["preflight"] = lambda: (None, home / "sdk")
        def sign(command, **kw):
            assert command[1] == "sign" and "--ks-pass" not in command
            assert Path(command[command.index("--ks")+1]) == key
            assert case in ("folder","zip","both","apk","new-cert")
            Path(command[command.index("--out")+1]).write_bytes(b"signed fixture")
        def verify(command, **kw):
            assert command[command.index("--expected-version")+1] == "8"
            assert command[command.index("--trusted-cert")+1] == old["certificate_sha256"]
            assert ("--previous" in command) == (case in ("both", "apk"))
            candidate = dict(old, version_code=8, certificate_sha256=("e" if case == "new-cert" else "b")*64)
            return json.dumps(dict(status="distribution_checks_passed",
                                   signature=dict(previous=old, candidate=candidate))).encode()
        with patch.object(Path, "home", return_value=home), patch.object(sys, "argv", ["update","0"*64 if case=="bad-hash" else digest]), \
                patch.object(subprocess,"run",side_effect=sign), patch.object(subprocess,"check_output",side_effect=verify), patch("builtins.print"):
            try:
                script["launch"]()
                assert case in ("folder","zip","both","apk")
            except ValueError:
                assert case not in ("folder","zip","both","apk")
        assert app.exists() == (case in ("folder","zip","both","apk","exists"))
        if case == "exists":
            assert app.read_bytes() == b"do not replace"
        assert key.exists() == (case != "no-key")
        if key.exists():
            assert key.read_bytes() == b"synthetic only"
print("ORION 7 to 8 local signing flow: 10 isolated scenarios passed")
