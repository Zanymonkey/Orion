"""Private first install only. Run locally from Terminal, never in CI or on a shared machine."""
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import stat
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parent
VERSION = 7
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


def key_path(folder):
    require(not folder.is_symlink(), "Dossier de signature invalide.")
    folder.mkdir(mode=0o700, parents=True, exist_ok=True)
    require(folder.stat().st_uid == os.getuid() and stat.S_IMODE(folder.stat().st_mode) == 0o700,
            "Le dossier de signature doit être privé.")
    key = folder / KEY
    require(not key.is_symlink(), "Lien symbolique refusé.")
    if key.exists():
        require(key.is_file() and key.stat().st_uid == os.getuid() and (key.stat().st_mode & 0o077) == 0,
                "La clé doit rester privée.")
    return key


def first_key(keytool, key):
    if not key.exists():
        require(not any(key.parent.iterdir()), "Dossier déjà utilisé. Restaure la clé initiale, sans en créer une autre.")
        print("Première installation uniquement. Si tu as déjà une clé ORION, arrête et restaure-la.")
        require(input("Pour créer la toute première clé ORION sur ce Mac, tape CREER : ") == "CREER",
                "Création annulée.")
        print("Choisis un mot de passe unique et conserve-le dans un gestionnaire privé.")
        with tempfile.TemporaryDirectory(dir=key.parent) as tmp:
            new_key = Path(tmp) / KEY
            subprocess.run([keytool, "-genkeypair", "-storetype", "PKCS12", "-keystore", new_key,
                            "-alias", ALIAS, "-keyalg", "RSA", "-keysize", "3072",
                            "-validity", "10000", "-dname", "CN=ORION Android"], check=True)
            new_key.chmod(0o600)
            os.link(new_key, key)
    print("Clé locale conservée dans", key.parent)
    print("Sauvegarde le fichier " + KEY + " sur un support privé chiffré. Ne partage jamais ce fichier.")
    print("Confirme le mot de passe de la clé pour lire le certificat public.")
    cert = subprocess.check_output([keytool, "-exportcert", "-storetype", "PKCS12",
                                    "-keystore", key, "-alias", ALIAS])
    require(len(cert) > 0, "Certificat introuvable.")
    return hashlib.sha256(cert).hexdigest()


def main():
    os.umask(0o077)
    keytool, sdk = preflight()
    source = (ROOT / "source.txt").read_text().strip()
    require(re.fullmatch("[a-f0-9]{40}", source), "Référence de compilation invalide.")
    print("ORION Android · code 7 · vérifie la référence GitHub", source)
    expected = input("Colle le SHA-256 de l’APK non signé fourni avec le bilan vérifié : ").strip().lower()
    apk = ROOT / "ORION-7-unsigned.apk"
    check_prepared(apk, expected)
    output = Path.home() / "Downloads" / "ORION-7.apk"
    receipt = output.with_suffix(".json")
    require(output.parent.is_dir() and not any(p.exists() or p.is_symlink() for p in (receipt, output)),
            "Téléchargements indisponible ou sortie déjà présente. Aucun remplacement.")
    key = key_path(Path.home() / "Library/Application Support/ORION/signature")
    trusted = first_key(keytool, key)
    with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
        signed = Path(tmp) / "signed.apk"
        copy = Path(tmp) / "prepared.apk"
        shutil.copyfile(apk, copy)
        check_prepared(copy, expected)
        print("Confirme une dernière fois le mot de passe pour signer sur ce Mac.")
        subprocess.run([sdk / "apksigner", "sign", "--ks", key, "--ks-key-alias", ALIAS,
                        "--ks-type", "PKCS12", "--out", signed, copy], check=True)
        result = json.loads(subprocess.check_output([sys.executable, "-I", "-B", ROOT / "verify-distribution.py",
                            "--build-tools", sdk, "--prepared-sha256", expected, "--trusted-cert", trusted,
                            "--expected-version", str(VERSION), copy, signed]))
        require(result.get("status") == "distribution_checks_passed", "Vérification finale refusée.")
        result["source_commit"] = source
        checked = Path(tmp) / "verified.json"
        checked.write_text(json.dumps(result, indent=2))
        os.link(signed, output)
        os.link(checked, receipt)
    print("Signature et contrôles réussis. Transfère uniquement ORION-7.apk depuis Téléchargements.")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, subprocess.SubprocessError, KeyboardInterrupt, EOFError) as error:
        print(str(error) if isinstance(error, ValueError) else "Opération interrompue. Conserve la clé si elle existe.",
              file=sys.stderr)
        sys.exit(1)
