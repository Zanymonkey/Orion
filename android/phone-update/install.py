"""Install the private ORION signer once. Python 3.11+, no third-party packages."""
import getpass
import hashlib
import json
import os
from pathlib import Path
import plistlib
import re
import runpy
import secrets
import shutil
import stat
import subprocess as sp
import sys
import tempfile
import zipfile

HOME = Path.home()
BASE = HOME / "Library/Application Support/ORION"
LOCAL = BASE / "telephone"
LABEL = "org.orion.radar.phone"
DOMAIN = "gui/" + str(os.getuid())
PLIST = HOME / "Library/LaunchAgents" / (LABEL+".plist")
BRIDGE = LOCAL / "orion-keychain"
FILES = ["relay.py","verify-distribution.py","verify-release-payload.py","tests/verify-apk-update.py"]
PREVIOUS = {
    7: ("426a02fa1d6785a75d4efd7c560abc042c867d8f","4095ad1e6e4bc8d71e98faa631167f0576ac97a66cfab687dc517f7dce18b11e"),
    8: ("8453c088c686955cb805b7978417feb0dd80852d","b19fc92765cc1be8d34b8f4c7f173a1f56c69e81ae8b978201e099eeb4f5f707"),
}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def call(*args, **kwargs):
    return sp.run(args, capture_output=True, timeout=160, check=True, **kwargs).stdout


def historical(sdk, details, downloads):
    for version in (8,7):
        apk = downloads / f"ORION-{version}.apk"
        report = apk.with_suffix(".json")
        require(not apk.is_symlink() and not report.is_symlink(), "Lien symbolique refusé.")
        older = None
        if report.exists():
            require(report.is_file() and report.stat().st_size <= 100000,"Reçu invalide.")
            info = json.loads(report.read_bytes())
            older = info["signature"]["candidate"]
            require((info["source_commit"],info["payload"]["unsigned_sha256"]) == PREVIOUS[version]
                    and info["status"]=="distribution_checks_passed" and info["alignment_verified"] is True
                    and info["payload"]["signed_sha256"]==older["apk_sha256"],"Reçu ORION incohérent.")
        if apk.exists():
            observed = details(sdk, apk)
            require(not older or observed == older, "APK et reçu différents. Aucune modification.")
            older = observed
        if older:
            require(older["version_code"]==version and older["debug"] is False
                    and older["package"]=="org.orion.radar"
                    and re.fullmatch(r"[a-f0-9]{64}",older["certificate_sha256"]), "Ancienne signature invalide.")
            return version, older["certificate_sha256"]
    raise ValueError("Replace ORION-7.json ou ORION-7.apk signé dans Téléchargements puis réessaie.")


def choose():
    print("Choisis un dossier privé déjà synchronisé avec ton téléphone. ORION y créera son propre sous-dossier.")
    answer = call("/usr/bin/osascript","-e",
                  'POSIX path of (choose folder with prompt "Dossier privé synchronisé avec Android, par exemple Mon Drive")')
    parent = Path(answer.decode().rstrip("\n")).resolve(strict=True)
    require(parent.is_dir() and not parent.is_relative_to(BASE) and parent != HOME
            and not BASE.is_relative_to(parent), "Choisis un dossier de synchronisation dédié.")
    root = parent/"ORION"
    if root.exists() or root.is_symlink():
        raise ValueError("Le dossier ORION existe déjà. Choisis un autre emplacement privé vide.")
    return root


def compile_bridge(src, folder, service):
    # Compile on this Mac to bind the private Keychain item to this exact helper.
    def literal(value):
        return json.dumps(str(value), ensure_ascii=False)
    cfg = {"LOCAL":folder,"USER_HOME":HOME,"PYTHON":Path(sys.executable).resolve(),"SERVICE":service}
    header = "".join(f"#define {k} {literal(v)}\n" for k,v in cfg.items())
    header += "static const struct { const char *path, *sha; } files[] = {\n"
    for filename in FILES+["config.json"]:
        sha = hashlib.sha256((folder/filename).read_bytes()).hexdigest()
        header += "{" + literal(filename) + ',"' + sha + '"},\n'
    header += "{NULL,NULL}};\n"
    with tempfile.TemporaryDirectory() as work:
        (Path(work)/"settings.h").write_text(header)
        binary = folder/"orion-keychain"
        call("/usr/bin/xcrun","clang","-Wall","-O2","-Wno-deprecated-declarations","-I",work,
             "-framework","Security","-framework","CoreFoundation",src,"-o",binary)
        binary.chmod(0o700)
        call("/usr/bin/codesign","--force","--sign","-","--options","runtime","--identifier",service,binary)
        call("/usr/bin/codesign","--verify","--strict",binary)


def registered():
    return sp.run(["/bin/launchctl","print",DOMAIN+"/"+LABEL],capture_output=True,timeout=10).returncode==0


def register():
    if not PLIST.exists():
        PLIST.parent.mkdir(exist_ok=True,parents=True)
        with PLIST.open("xb") as f:
            plistlib.dump({"Label":LABEL,"ProgramArguments":[str(BRIDGE)],"RunAtLoad":True,
                           "StartInterval":120, "LimitLoadToSessionType":"Aqua",
                           "ProcessType":"Background","Umask":0o077},f)
    require(plistlib.loads(PLIST.read_bytes())["ProgramArguments"]==[str(BRIDGE)],"Configuration inattendue.")
    if not registered():
        call("/bin/launchctl","bootstrap",DOMAIN,PLIST)
    require(registered(),"L’agent n’a pas démarré. Vérifie les éléments en arrière-plan dans Réglages Système.")


def control(action):
    if action in ("stop","forget"):
        if registered():
            call("/bin/launchctl","bootout",DOMAIN+"/"+LABEL)
        if PLIST.exists():
            require(plistlib.loads(PLIST.read_bytes())["ProgramArguments"]==[str(BRIDGE)],"Fichier d’agent différent.")
            PLIST.unlink()
        if action=="forget" and BRIDGE.exists():
            call(BRIDGE,"forget")
            print("Mot de passe retiré du trousseau pour ce relais. La clé ORION est conservée.")
        print("Signature automatique arrêtée. Aucune suppression d’APK.")
        return
    require(BRIDGE.is_file() and (LOCAL/"ready").is_file(), "Installation incomplète.")
    if action=="start":
        register()
    if action=="status" or action=="start":
        print("Agent chargé." if registered() else "Agent arrêté.")
        if (LOCAL/"etat.txt").is_file():
            print((LOCAL/"etat.txt").read_text())
        return
    raise ValueError("Commande inconnue.")


def install():
    require(sys.platform=="darwin" and sys.version_info>=(3,11) and os.getuid()!=0 and not os.getenv("CI"),
            "Utilise Terminal sur ton Mac personnel avec Python 3.11 ou plus récent.")
    os.umask(0o077)
    if len(sys.argv)>1:
        return control(sys.argv[1])
    require(sys.stdin.isatty(),"Ouvre Terminal sur ton Mac.")
    if (LOCAL/"ready").exists():
        return control("start")
    require(not LOCAL.exists() and not LOCAL.is_symlink() and not PLIST.exists()
            and not PLIST.is_symlink() and not registered(),"Une installation est déjà présente. Ne supprime rien.")
    require(not BASE.is_symlink() and BASE.resolve()==BASE,"Vérifie le dossier privé ORION.")
    if sp.run(["/usr/bin/xcrun","--find","clang"],capture_output=True,timeout=25).returncode:
        raise ValueError("Installe les outils gratuits Apple avec xcode-select --install puis relance cette commande.")
    with tempfile.TemporaryDirectory() as work:
        initial = Path(work)
        with zipfile.ZipFile(Path(sys.argv[0])) as z:
            for file in FILES+["bridge.c","ORION-8.zip"]:
                p=initial/file
                p.parent.mkdir(parents=True,exist_ok=True)
                p.write_bytes(z.read(file))
        relay = runpy.run_path(str(initial/"relay.py"))
        sdk=relay["SDK"]
        java=relay["JAVA"]
        require((java/"bin/keytool").is_file() and all((sdk/n).is_file()
                for n in ("aapt","zipalign","apksigner")), "Android Studio et les Build Tools 35.0.0 sont nécessaires.")
        key=BASE/"signature/orion-release.p12"
        relay["check_local_key"](key)
        env={"PATH":str(java/"bin")+":/usr/bin:/bin:/usr/sbin:/sbin","JAVA_HOME":str(java),
             "HOME":str(HOME),"LC_ALL":"en_US.UTF-8"}
        for k in ("JAVA_TOOL_OPTIONS","_JAVA_OPTIONS","JDK_JAVA_OPTIONS","JAVA_OPTS","CLASSPATH"):
            os.environ.pop(k,None)
        os.environ.update(env)
        details=runpy.run_path(str(initial/"tests/verify-apk-update.py"))["apk_details"]
        version, cert = historical(sdk, details, HOME/"Downloads")
        zipped=(initial/"ORION-8.zip").read_bytes()
        relay["unpack"](zipped,8)
        root=choose()
        print("Dossier privé choisi",root)
        print("Chaque ZIP officiel déposé dans A-signer autorise sa signature. Ne partage jamais ce dossier.")
        print("Le mot de passe sera conservé par le trousseau local. Vérification automatique toutes les 2 minutes.")
        print("Première mise à jour vers ORION 8 incluse." if version==7 else "Version 8 déjà préparée.")
        secret=getpass.getpass("Mot de passe de la clé ORION sur ce Mac (invisible) : ").encode()
        require(0<len(secret)<4095 and not any(x in secret for x in (b"\r",b"\n",b"\0")),"Entrée refusée.")
        try:
            exported=call(java/"bin/keytool","-exportcert","-keystore",key,"-alias","orion","-storetype","PKCS12",
                          env=env,input=secret+b"\n")
        except sp.CalledProcessError:
            raise ValueError("Vérifie ton mot de passe local. Aucune clé créée.")
        require(hashlib.sha256(exported).hexdigest()==cert,"Certificat différent. Garde ORION installée.")
        pairing=secrets.token_hex(16)
        conf=dict(folder=str(root),certificate=cert,id=pairing)
        LOCAL.mkdir(mode=0o700)
        stored=False
        made=[]
        try:
            for file in FILES:
                path=LOCAL/file
                path.parent.mkdir(mode=0o700,parents=True,exist_ok=True)
                path.write_bytes((initial/file).read_bytes())
            (LOCAL/"config.json").write_text(json.dumps(conf))
            (LOCAL/"state.json").write_text(json.dumps(dict(version=version)))
            compile_bridge(initial/"bridge.c",LOCAL,LABEL+"."+pairing)
            for path in (root,root/"A-signer",root/"Installer"):
                path.mkdir()
                made.append(path)
            with (root/"liaison.txt").open("x") as f:
                f.write(pairing)
            if version == 7:
                relay["put"](root/"A-signer/ORION-8.zip",zipped)
            elif (HOME/"Downloads/ORION-8.apk").is_file():
                existing=HOME/"Downloads/ORION-8.apk"
                proven=details(sdk,existing)
                data=relay["read"](existing)
                require(proven["certificate_sha256"]==cert and proven["version_code"]==8
                        and not proven["debug"] and proven["apk_sha256"]==relay["digest"](data),
                        "L’APK signé a changé. Arrêt.")
                relay["commit_apk"](LOCAL,{},8,data,PREVIOUS[8][0],relay["PIN8"])
            call(BRIDGE,"store",input=secret+b"\n",env=env)
            stored=True
            del secret
            print("Contrôle du trousseau et de la liaison…")
            call(BRIDGE,env=env)
            verified=json.loads((LOCAL/"state.json").read_bytes())
            require(verified["version"]==8 and (version==8 or verified.get("signed")),
                    "Mise à jour non confirmée. Garde ta version actuelle.")
            (LOCAL/"ready").touch()
        except BaseException:
            if stored:
                try:
                    call(BRIDGE,"forget")
                except Exception:
                    print("Arrêt. Retire le mot de passe du relais avec la commande forget.")
                    raise
            if root in made:
                notice=root/"etat.txt"
                if notice.is_file() and not notice.is_symlink() and (LOCAL/"etat.txt").is_file():
                    if notice.read_bytes()==(LOCAL/"etat.txt").read_bytes():
                        notice.unlink()
                for file, value in [(root/"liaison.txt",pairing.encode()),(root/"A-signer/ORION-8.zip",zipped)]:
                    if file.is_file() and not file.is_symlink() and file.read_bytes()==value:
                        file.unlink()
                for path in reversed(made):
                    try:
                        path.rmdir()
                    except OSError:
                        pass
            shutil.rmtree(LOCAL)
            raise
        register()
        print("Relais ORION enregistré. Le Mac doit être réveillé avec ta session ouverte.")
        if verified.get("signed"):
            print("Sur Android, ouvre ORION → Installer → ORION-8.apk, puis Mettre à jour.")
        else:
            print("Tu peux déposer la prochaine archive officielle depuis ton téléphone dans ORION → A-signer.")


if __name__=="__main__":
    try:
        install()
    except Exception as error:
        if isinstance(error,sp.CalledProcessError):
            print("Étape locale refusée ou en erreur",Path(str(error.cmd[0])).name,"(code",error.returncode,").")
        elif type(error) is ValueError:
            print(str(error))
        else:
            print("Installation interrompue.",type(error).__name__)
        print("Garde ta clé et ORION installée. Ne communique ni clé ni mot de passe.")
        sys.exit(1)
