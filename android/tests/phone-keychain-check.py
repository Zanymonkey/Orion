"""Only on disposable macOS GitHub-hosted CI. Never reads the ORION account."""
import hashlib
import os
from pathlib import Path
import runpy
import secrets
import subprocess as sp
import sys
import tempfile

assert sys.platform=="darwin" and os.environ.get("GITHUB_ACTIONS")=="true"
assert os.environ.get("RUNNER_ENVIRONMENT")=="github-hosted"
base = Path(__file__).resolve().parents[1]/"phone-update"
install=runpy.run_path(str(base/"install.py"))
with tempfile.TemporaryDirectory() as work:
    home=Path(work).resolve()/"test privé"
    home.mkdir(mode=0o700)
    for name in install["FILES"]+["config.json"]:
        path=home/name
        path.parent.mkdir(parents=True,exist_ok=True)
        path.write_text("")
    stub=home/"relay.py"
    dummy=secrets.token_hex(24).encode()
    stub.write_text("""import socket,hashlib,os
with socket.socket(fileno=os.dup(0)) as s:
    s.sendall(b'K')
    b=s.makefile('rb').readline()
    if hashlib.sha256(b).hexdigest()!=%r: raise SystemExit(21)
""" % hashlib.sha256(dummy+b"\n").hexdigest())
    service="org.orion.disposable."+secrets.token_hex(16)
    install["compile_bridge"](base/"bridge.c",home,service)
    bridge=home/"orion-keychain"
    try:
        sp.run([bridge,"store"],input=dummy+b"\n",check=True,timeout=20)
        check=sp.run([bridge],capture_output=True,timeout=30)
        assert not check.stdout and not check.stderr and not check.returncode,check.returncode
        stub.write_text("raise SystemExit(0)")
        assert sp.run([bridge],timeout=20).returncode==5
    finally:
        sp.run([bridge,"forget"],check=True,timeout=20)
    print("ORION macOS bridge verified with a disposable item. Modified relay rejected.")
