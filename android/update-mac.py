"""Existing code 7 key only. Run locally from Terminal, never in CI or on a shared machine."""
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import stat
import runpy
import subprocess
import sys
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parent
VERSION = 8
ALIAS = "orion"
KEY = "orion-release.p12"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def preflight():
    require(sys.platform == "darwin" and not os.getenv("CI") and sys.stdin.isatty(),
            "Ouvre Terminal sur ton Mac privé.")
    require(sys.version_info >= (3, 11), "Python 3.11 ou plus récent est nécessaire.")
    studio = Path("/Applications/Android Studio.app/Contents/jbr/Contents/Home")
    home = Path.home()
    jdk = studio if (studio / "bin/keytool").is_file() else Path(os.environ.get("JAVA_HOME", "/nonexistent"))
    sdk = Path(os.environ.get("ANDROID_HOME", home / "Library/Android/sdk")) / "build-tools/35.0.0"
    require(jdk.is_absolute() and (jdk / "bin/keytool").is_file(), "Installe Android Studio ou indique JAVA_HOME.")
    require(sdk.is_absolute() and all((sdk / t).is_file() for t in ("aapt", "apksigner", "zipalign")),
            "Dans le SDK Manager d’Android Studio, installe Android SDK Build-Tools 35.0.0.")
    os.environ["JAVA_HOME"] = str(jdk)
    os.environ["PATH"] = str(jdk / "bin") + ":/usr/bin:/bin:/usr/sbin:/sbin"
    for name in ("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS", "JAVA_OPTS", "CLASSPATH"):
        os.environ.pop(name, None)
    return jdk / "bin/keytool", sdk


def check_prepared(apk, expected):
    require(re.fullmatch(r"[a-f0-9]{64}", expected), "Empreinte invalide.")
    require(not apk.is_symlink() and apk.is_file(), "Fichier de préparation absent.")
    with apk.open("rb") as stream:
        require(hashlib.file_digest(stream, "sha256").hexdigest() == expected,
                "Le fichier ne correspond pas au contrôle GitHub. Arrêt avant la signature.")


def existing_key(home):
    folder = home / "Library/Application Support/ORION/signature"
    key = folder / KEY
    require(not folder.is_symlink() and folder.is_dir() and folder.stat().st_uid == os.getuid()
            and stat.S_IMODE(folder.stat().st_mode) == 0o700, "Dossier de signature absent ou non privé.")
    require(not key.is_symlink() and key.is_file() and key.stat().st_uid == os.getuid()
            and (key.stat().st_mode & 0o077) == 0, "Clé originale indisponible. Ne crée pas une autre clé.")
    return key


def previous_identity(downloads, sdk):
    previous = downloads / "ORION-7.apk"
    receipt = previous.with_suffix(".json")
    require(not previous.is_symlink() and not receipt.is_symlink(), "Lien symbolique refusé.")
    candidate = None
    if receipt.exists():
        require(receipt.is_file() and receipt.stat().st_size <= 100000, "Reçu ORION 7 invalide.")
        data = json.loads(receipt.read_text(encoding="utf-8"))
        require(data["source_commit"] == "426a02fa1d6785a75d4efd7c560abc042c867d8f"
                and data["status"] == "distribution_checks_passed"
                and data["payload"]["unsigned_sha256"] == "4095ad1e6e4bc8d71e98faa631167f0576ac97a66cfab687dc517f7dce18b11e"
                and data["alignment_verified"] is True, "Le reçu ne correspond pas à ORION 7.")
        candidate = data["signature"]["candidate"]
        require(candidate["apk_sha256"] == data["payload"]["signed_sha256"], "Reçu ORION 7 incohérent.")
    if previous.exists():
        read = runpy.run_path(str(ROOT / "tests/verify-apk-update.py"))["apk_details"]
        observed = read(sdk, previous)
        require(candidate is None or observed == candidate, "ORION 7 et son reçu sont différents. Arrêt.")
        candidate = observed
    require(candidate is not None, "Replace ORION-7.json ou ORION-7.apk signé dans Téléchargements.")
    require(candidate["version_code"] == 7 and candidate["package"] == "org.orion.radar"
            and candidate["debug"] is False and re.fullmatch(r"[a-f0-9]{64}", candidate["certificate_sha256"]),
            "La version précédente doit être ORION 7 signée avec ta clé.")
    return candidate, previous if previous.exists() else None


def main():
    os.umask(0o077)
    _, sdk = preflight()
    home = Path.home()
    key = existing_key(home)
    source = (ROOT / "source.txt").read_text().strip()
    require(re.fullmatch("[a-f0-9]{40}", source), "Référence de compilation invalide.")
    print("Mise à jour ORION 7 → 8 · compilation", source)
    require(len(sys.argv) <= 2, "Un seul argument attendu, l’empreinte publique de l’APK.")
    expected = (sys.argv[1] if len(sys.argv) == 2 else input("SHA-256 de l’APK non signé du bilan vérifié : ")).strip().lower()
    apk = ROOT / "ORION-8-unsigned.apk"
    check_prepared(apk, expected)
    output = home / "Downloads/ORION-8.apk"
    receipt = output.with_suffix(".json")
    require(output.parent.is_dir() and not any(p.exists() or p.is_symlink() for p in (receipt, output)),
            "Téléchargements indisponible ou sortie déjà présente. Aucun remplacement.")
    baseline, previous = previous_identity(output.parent, sdk)
    trusted = baseline["certificate_sha256"]
    with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
        signed = Path(tmp) / "signed.apk"
        copy = Path(tmp) / "prepared.apk"
        shutil.copyfile(apk, copy)
        check_prepared(copy, expected)
        print("Entre le mot de passe de ta clé ORION existante dans ce terminal.")
        subprocess.run([sdk / "apksigner", "sign", "--ks", key, "--ks-key-alias", ALIAS,
                        "--ks-type", "PKCS12", "--out", signed, copy], check=True)
        args = [sys.executable, "-I", "-B", ROOT / "verify-distribution.py", "--build-tools", sdk,
                "--prepared-sha256", expected, "--trusted-cert", trusted, "--expected-version", str(VERSION)]
        if previous is not None:
            args.extend(["--previous", previous])
        result = json.loads(subprocess.check_output([*args, copy, signed]))
        checked_app = result["signature"]["candidate"]
        require(result.get("status") == "distribution_checks_passed" and checked_app["version_code"] == VERSION
                and checked_app["certificate_sha256"] == trusted and checked_app["debug"] is False
                and (previous is None or result["signature"]["previous"] == baseline),
                "Mise à jour incompatible. Garde ORION 7 installée.")
        result["source_commit"] = source
        result["baseline_proof"] = "previous_apk" if previous is not None else "previous_receipt"
        checked = Path(tmp) / "verified.json"
        checked.write_text(json.dumps(result, indent=2))
        os.link(signed, output)
        os.link(checked, receipt)
    print("Mise à jour vérifiée. Transfère seulement ORION-8.apk depuis Téléchargements, puis choisis Mettre à jour.")
    print("Ne désinstalle pas ORION. Garde la clé et les reçus sur ton Mac.")


def launch():
    # Allow either Python's ZIP application mode or the folder unpacked by macOS.
    global ROOT
    if ROOT.is_dir():
        main()
        return
    os.umask(0o077)
    allowed = {"source.txt", "ORION-8-unsigned.apk", "verify-distribution.py",
               "verify-release-payload.py", "tests/verify-apk-update.py"}
    with tempfile.TemporaryDirectory() as work:
        with zipfile.ZipFile(ROOT) as archive:
            require(sum(item.file_size for item in archive.infolist()) < 50_000_000, "Archive trop grande.")
            for name in sorted(allowed):
                require(archive.namelist().count(name) == 1, "Archive incomplète ou ambiguë.")
                target = Path(work) / name
                target.parent.mkdir(exist_ok=True)
                target.write_bytes(archive.read(name))
        ROOT = Path(work)
        main()


if __name__ == "__main__":
    try:
        launch()
    except (OSError, ValueError, TypeError, KeyError, zipfile.BadZipFile, subprocess.SubprocessError, KeyboardInterrupt, EOFError) as error:
        print(str(error) if isinstance(error, ValueError) else "Mise à jour interrompue. Conserve la clé et ORION 7.",
              file=sys.stderr)
        sys.exit(1)
