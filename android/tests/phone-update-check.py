"""Strict approval, sync failure and signing tests. Only disposable credentials."""
import hashlib
import io
import json
import os
from pathlib import Path
import runpy
import sys
import tempfile
import zipfile

src = Path(__file__).resolve().parents[1]
r = runpy.run_path(str(src/"phone-update/relay.py"))
source = "a"*40
run = 1234567890
branch = "orion/v1-candidate-9"
repo = {"id": 1488385504}
calls = []
count = 0


def refuse(fn):
    global count
    try:
        fn()
    except (ValueError, KeyError, OSError, zipfile.BadZipFile):
        count += 1
        return
    raise AssertionError("Unexpected acceptance")


def package(extra=False):
    data = io.BytesIO()
    with zipfile.ZipFile(data, "w") as a:
        a.writestr("source.txt", source+"\n")
        a.writestr("run.txt", f"{run}\n")
        a.writestr("ORION-9-unsigned.apk", b"fixture")
        if extra:
            a.writestr("../outside", b"unexpected")
    return data.getvalue()


data = package()
full = hashlib.sha256(data).hexdigest()


def api(url, bad=""):
    calls.append(url)
    if "/artifacts" in url:
        item = dict(name="orion-9-mac-unsigned", expired=bad=="expired",
                    digest="sha256:"+("0"*64 if bad=="digest" else full))
        return {"artifacts": [item, item] if bad=="duplicate" else [item]}
    if "/jobs?" in url:
        checks = [dict(name=n, conclusion="failure" if bad=="jobs" else "success") for n in r["CHECKS"]]
        return dict(jobs=[dict(head_sha=source, conclusion="success", steps=checks)])
    if url.startswith("git/ref/"):
        return dict(object=dict(sha=source if bad!="branch" else "d"*40))
    if url.startswith("compare/"):
        return dict(ahead_by=1, commits=[dict(sha=source, parents=[{}])],
                    files=[dict(filename="android/phone-release.txt" if bad!="tree" else "app.java", status="added")])
    obj = dict(id=run, workflow_id=r["WORKFLOW"], path=".github/workflows/android.yml",
               event="push", status="completed", conclusion="success", head_sha=source,
               repository=repo, head_repository=repo, head_branch=branch, actor={"login":"Zanymonkey"})
    if bad in obj:
        obj[bad] = {"id": 1, "login": "fork"} if bad in ("actor", "repository", "head_repository") else "bad"
    return obj


def fake(apk, version, cert, password):
    assert apk == b"fixture" and version == 9 and cert=="c"*64
    calls.append("sign")
    return b"verified"


def tests():
    with tempfile.TemporaryDirectory() as temp:
        local = Path(temp).resolve()
        root = local/"ORION"
        root.mkdir()
        (root/"liaison.txt").write_text("paired")
        inbox = root/"A-signer"
        inbox.mkdir()
        (root/"Installer").mkdir()
        job = inbox/"ORION-9.zip"
        job.write_bytes(data)
        conf = dict(folder=str(root), id="paired", certificate="c"*64)
        state = dict(version=8)
        for bad in ("id","workflow_id","path","event","status","conclusion","head_sha","repository",
                    "head_repository","head_branch","actor","expired","digest","duplicate","jobs","tree","branch"):
            refuse(lambda: r["process"](local,conf,state,get=lambda u:api(u,bad),signer=fake))
        assert not (local/"state.json").exists() and "sign" not in calls
        for other in (package(True), b"", b"bad zip"):
            refuse(lambda: r["unpack"](other,9,api))
        refuse(lambda:r["unpack"](data,8,api))
        refuse(lambda:r["unpack"](data,7,api))
        refuse(lambda:r["unpack"](data,10,api))
        job.unlink()
        job.symlink_to(root/"liaison.txt")
        refuse(lambda:r["process"](local,conf,state,get=api,signer=fake))
        job.unlink()
        job.write_bytes(data)
        refuse(lambda:r["process"](local,dict(conf,id="other"),state,get=api,signer=fake))
        def once():
            return r["process"](local,conf,state,get=api,signer=fake)
        assert once()==9 and json.loads((local/"state.json").read_bytes())["version"]==9
        out=root/"Installer/ORION-9.apk"
        assert out.read_bytes()==b"verified"
        out.unlink()
        calls_before=len(calls)
        assert once()==9 and out.read_bytes()==b"verified" and len(calls)==calls_before
        out.write_bytes(b"tamper")
        refuse(once)
        assert out.read_bytes()==b"tamper" and calls.count("sign")==1
        badging=("package: name='org.orion.radar' versionCode='9' versionName='test'\n"
                 "sdkVersion:'26'\ntargetSdkVersion:'35'\n"+"".join(
                 f"uses-permission: name='android.permission.{n}'\n" for n in r["ALLOWED"]))
        r["manifest"](badging,9)
        for invalid in (badging.replace("radar","fork"), badging.replace("Code='9'","Code='8'"),
                        badging+"application-debuggable\n",badging+"uses-permission: name='android.permission.CAMERA'\n"):
            refuse(lambda:r["manifest"](invalid,9))
    print("ORION phone inbox, no re-sign on retry, delivery and", count, "refusal checks passed")


if len(sys.argv)==1:
    tests()
else:
    sdk, unsigned, key, trusted, code = sys.argv[1:]
    # Use the same path as the local signer, including stdin and release checks.
    sign = r["sign"]
    os.chmod(key,0o600)
    with tempfile.TemporaryDirectory() as temp:
        original = Path(unsigned).read_bytes()
        result = sign(original,int(code),trusted,lambda:os.environ["ORION_FIXTURE_PASSWORD"].encode(),
                      Path(sdk),Path(key).resolve(),"orion-fixture")
        assert result != original
        print("ORION mobile signing verified with real Android SDK and disposable key")
