"""ORION phone inbox, no server or GitHub credentials. Never execute a file from the inbox."""
import contextlib
import fcntl
import hashlib
import io
import json
import os
from pathlib import Path
import re
import runpy
import socket
import stat
import subprocess as sp
import sys
import tempfile
import zipfile

HERE = Path(__file__).resolve().parent
PROJECT = HERE.parent if HERE.name == "phone-update" else HERE
SDK = Path.home() / "Library/Android/sdk/build-tools/35.0.0"
JAVA = Path("/Applications/Android Studio.app/Contents/jbr/Contents/Home")
KEY = HERE.parent / "signature/orion-release.p12"
PKG = "org.orion.radar"
REPO = "Zanymonkey/Orion"
REPO_ID = 1488385504
WORKFLOW = 450482494
PIN8 = "84b43719df41de0368c84ea09b363fe7a6f49376d1226a5865aa929743b5b31b"
SRC8 = "8453c088c686955cb805b7978417feb0dd80852d"
APK8 = "b19fc92765cc1be8d34b8f4c7f173a1f56c69e81ae8b978201e099eeb4f5f707"
LIMIT = 24000000
ALLOWED = {"INTERNET", "ACCESS_NETWORK_STATE", "POST_NOTIFICATIONS", "RECEIVE_BOOT_COMPLETED"}
CHECKS = {"Test installation, widget and update continuity on API 35",
          "Test declared Android 8 minimum (API 26)",
          "Rehearse release signing with a disposable key (not distributed)",
          "Stage qualified phone update", "Save qualified phone update"}


def require(test, why="Contrôle refusé"):
    if not test:
        raise ValueError(why)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def restricted(path, directory=False):
    st = path.lstat()
    require(st.st_uid == os.getuid() and st.st_mode & 0o077 == 0
            and (stat.S_ISDIR(st.st_mode) if directory else stat.S_ISREG(st.st_mode)), "Accès privé requis")


def read(path, size=LIMIT):
    # File Provider may hydrate files lazily. Snapshot once, without following a symlink.
    with os.fdopen(os.open(path, os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK), "rb") as stream:
        st = os.fstat(stream.fileno())
        require(stat.S_ISREG(st.st_mode) and 0 < st.st_size <= size, "Fichier incomplet")
        b = stream.read(size + 1)
        require(len(b) == st.st_size, "Synchronisation en cours")
        return b


def put(path, data):
    require(not path.is_symlink() and (not path.exists() or path.is_file()))
    fd, name = tempfile.mkstemp(dir=path.parent, prefix=".orion-")
    try:
        with os.fdopen(fd, "wb") as stream:
            stream.write(data)
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(name, path)
    finally:
        Path(name).unlink(missing_ok=True)


def api(tail):
    # No redirect, no netrc, no request to a URL contained in a release.
    url = "https://api.github.com/repos/" + REPO + "/" + tail
    reply = sp.run(["/usr/bin/curl", "-q", "-fsS", "--proto", "=https", "--max-time", "22",
                    "--max-filesize", "3000000", "-H", "Accept: application/vnd.github+json",
                    "-H", "X-GitHub-Api-Version: 2022-11-28", "-A", "ORION-Release/1", url],
                   capture_output=True, timeout=28, check=True)
    return json.loads(reply.stdout)


def provenance(version, source, run, sha, get=api):
    branch = f"orion/v1-candidate-{version}"
    base = f"actions/runs/{run}"
    record = get(base)
    require(record["id"] == run and record["event"] == "push" and record["head_sha"] == source
            and record["status"] == "completed" and record["conclusion"] == "success"
            and record["head_branch"] == branch and record["actor"]["login"] == "Zanymonkey"
            and record["repository"]["id"] == record["head_repository"]["id"] == REPO_ID
            and record["workflow_id"] == WORKFLOW and record["path"] == ".github/workflows/android.yml",
            "Compilation non qualifiée")
    matches = [a for a in get(base + "/artifacts?per_page=100")["artifacts"]
               if a["name"] == f"orion-{version}-mac-unsigned"]
    require(len(matches) == 1 and matches[0]["expired"] is False
            and matches[0]["digest"] == "sha256:" + sha, "Archive absente, expirée ou modifiée")
    jobs = get(base + "/jobs?filter=latest")["jobs"]
    require(any(j["head_sha"] == source and j["conclusion"] == "success"
                and CHECKS <= {s["name"] for s in j["steps"] if s["conclusion"] == "success"}
                for j in jobs), "Essais Android à vérifier")
    require(get("git/ref/heads/" + branch)["object"]["sha"] == source, "Version remplacée")
    # The only candidate-specific change allowed outside the integrated tree is its version.
    diff = get("compare/main..." + source)
    require(diff["ahead_by"] == 1 and len(diff["commits"]) == len(diff["files"]) == 1
            and diff["commits"][0]["sha"] == source and len(diff["commits"][0]["parents"]) == 1
            and diff["files"][0]["filename"] == "android/phone-release.txt"
            and diff["files"][0]["status"] == "added", "Code différent de la branche validée")


def unpack(data, version, get=api):
    full = digest(data)
    require(8 <= version <= 999999 and 0 < len(data) <= LIMIT)
    if version == 8:
        require(full == PIN8, "Archive 8 modifiée")
    name = f"ORION-{version}-unsigned.apk"
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        entries = archive.infolist()
        require(len(entries) <= 10 and sum(e.file_size for e in entries) <= LIMIT
                and all(e.filename == e.orig_filename and not e.flag_bits & 1 and
                        e.compress_type in (zipfile.ZIP_STORED, zipfile.ZIP_DEFLATED) for e in entries))
        if version != 8:
            require(sorted(archive.namelist()) == sorted(["source.txt", "run.txt", name]))
        require(archive.getinfo("source.txt").file_size == 41)
        source = archive.read("source.txt").decode("ascii")
        require(re.fullmatch(r"[a-f0-9]{40}\n", source))
        source = source.strip()
        if version == 8:
            require(source == SRC8)
        else:
            require(archive.getinfo("run.txt").file_size <= 19)
            number = archive.read("run.txt").decode("ascii")
            require(re.fullmatch(r"[1-9][0-9]{6,17}\n", number))
            provenance(version, source, int(number), full, get)
        apk = archive.read(name)
        require(apk and (version != 8 or digest(apk) == APK8))
    return apk, source


def setup_env():
    os.umask(0o077)
    os.environ.clear()
    os.environ.update(PATH=str(JAVA / "bin") + ":/usr/bin:/bin:/usr/sbin:/sbin",
                      JAVA_HOME=str(JAVA), HOME=str(Path.home()), LC_ALL="en_US.UTF-8")


def command(*args, secret=None):
    return sp.run(list(args), input=secret, capture_output=True, check=True, timeout=120).stdout


def manifest(text, version):
    lines = text.splitlines()
    packages = [x for x in lines if x.startswith("package:")]
    require(len(packages) == 1 and packages[0].startswith(
        f"package: name='{PKG}' versionCode='{version}' "), "Identité ORION incorrecte")
    require("application-debuggable" not in text and "application-testOnly" not in text
            and re.findall(r"^sdkVersion:'(\d+)'$", text, re.M) == ["26"]
            and re.findall(r"^targetSdkVersion:'(\d+)'$", text, re.M) == ["35"])
    granted = set(re.findall(r"^uses-permission[^:]*: name='([^']+)'", text, re.M))
    require(granted == {"android.permission." + p for p in ALLOWED}, "Permissions modifiées")


def check_local_key(key):
    restricted(key.parent, True)
    restricted(key)
    require(key.resolve() == key)


def sign(apk, version, trusted, password, sdk=SDK, key=KEY, alias="orion"):
    check_local_key(key)
    require(re.fullmatch(r"[0-9a-f]{64}", trusted))
    with tempfile.TemporaryDirectory() as work:
        unsigned, signed = Path(work)/"in.apk", Path(work)/"out.apk"
        unsigned.write_bytes(apk)
        command(sdk/"zipalign", "-c", "-P", "16", "4", unsigned)
        manifest(command(sdk/"aapt", "dump", "badging", unsigned).decode(), version)
        verify = runpy.run_path(str(PROJECT/"verify-distribution.py"))["verify"]
        secret = password()
        require(secret and b"\n" not in secret and b"\r" not in secret)
        command(sdk/"apksigner", "sign", "--ks", key, "--ks-key-alias", alias,
                "--ks-type", "PKCS12", "--ks-pass", "stdin", "--out", signed, unsigned,
                secret=secret+b"\n")
        del secret
        result = verify(sdk, unsigned, signed, digest(apk), trusted, version)
        output = read(signed)
        require(result["status"] == "distribution_checks_passed"
                and result["signature"]["candidate"]["apk_sha256"] == digest(output))
        return output


def folder(config):
    root = Path(config["folder"])
    require(root.is_absolute() and root.resolve() == root and root.is_dir()
            and root.name == "ORION" and read(root/"liaison.txt", 100) == config["id"].encode(),
            "Dossier de liaison indisponible")
    for name in ("A-signer", "Installer"):
        child = root / name
        require(child.is_dir() and not child.is_symlink())
    return root


def request_secret():
    # The native launcher is the sole peer of fd 0. No TCP or filesystem socket.
    with socket.socket(fileno=os.dup(0)) as channel:
        channel.settimeout(12)
        channel.sendall(b"K")
        response = channel.makefile("rb").readline(4097)
        require(1 < len(response) <= 4096 and response.endswith(b"\n"), "Trousseau indisponible")
        return response[:-1]


def commit_apk(local, state, code, output, source, full):
    put(local/f"ORION-{code}.apk", output)
    new = dict(version=code, signed=digest(output), source=source, archive=full)
    put(local/"state.json", json.dumps(new).encode())
    state.update(new)


def deliver(local, root, state):
    code = state["version"]
    if not state.get("signed"):
        return
    name = f"ORION-{code}.apk"
    dest = root/"Installer"/name
    if dest.exists():
        require(digest(read(dest)) == state["signed"], "APK de sortie modifié. Retire uniquement la copie du dossier Installer.")
        return
    output = read(local/name)
    require(digest(output) == state["signed"])
    put(dest, output)
    require(digest(read(dest)) == state["signed"], "Copie à vérifier")


def process(local, conf, state, password=request_secret, get=api, signer=sign):
    root = folder(conf)
    items = {}
    for path in (root/"A-signer").iterdir():
        match = re.fullmatch(r"ORION-([1-9][0-9]{0,5})\.zip", path.name)
        if match and int(match[1]) > state["version"]:
            items[int(match[1])] = path
    if items:
        code = max(items)
        data = read(items[code])
        apk, source = unpack(data, code, get)
        require(code > state["version"] >= 7)
        folder(conf)
        out = signer(apk, code, conf["certificate"], password)
        commit_apk(local, state, code, out, source, digest(data))
    deliver(local, folder(conf), state)
    return state["version"]


def status(local, root, message):
    for path in [local/"etat.txt"] + ([root/"etat.txt"] if root else []):
        try:
            if not path.exists() or read(path, 512) != message.encode():
                put(path, message.encode())
        except (OSError, ValueError):
            pass


def run():
    setup_env()
    restricted(HERE, True)
    with (HERE/"lock").open("a") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        root = None
        try:
            conf = json.loads(read(HERE/"config.json", 16384))
            state = json.loads(read(HERE/"state.json", 4096))
            root = folder(conf)
            if not (HERE/"ready").exists() and state["version"] == 8:
                # A previously prepared version has no signing request to exercise the pairing.
                public = command(JAVA/"bin/keytool", "-exportcert", "-keystore", KEY, "-alias", "orion",
                                 "-storetype", "PKCS12", secret=request_secret()+b"\n")
                require(digest(public) == conf["certificate"], "Trousseau indisponible")
            code = process(HERE, conf, state)
            message = (f"ORION {code} prêt. Ouvre Installer/ORION-{code}.apk."
                       if state.get("signed") else f"ORION {code} enregistré. En attente d’une mise à jour plus récente.")
            status(HERE, root, message)
            return 0
        except Exception as error:
            reason = str(error) if type(error) is ValueError and str(error) in {
                "Trousseau indisponible", "Compilation non qualifiée", "Permissions modifiées",
                "Identité ORION incorrecte", "Archive absente, expirée ou modifiée",
                "APK de sortie modifié. Retire uniquement la copie du dossier Installer.",
                "Dossier de liaison indisponible", "Essais Android à vérifier",
                "Code différent de la branche validée", "Version remplacée"
            } else "Synchronisation, fichier ou contrôle indisponible"
            status(HERE, root, reason + ". Garde ORION installée. Nouvel essai automatique.")
            return 1


if __name__ == "__main__":
    raise SystemExit(run())
