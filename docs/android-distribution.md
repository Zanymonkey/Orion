# Vérifier un APK ORION avant sa distribution

ORION peut être distribué sous forme d’APK signé sans compte ChatGPT,
sans Dot et sans Google Play. Ne pas utiliser les APK de débogage de
GitHub Actions comme canal de mises à jour. La signature de distribution
doit rester sous le contrôle du mainteneur et être sauvegardée hors du
dépôt et des runners. Ce projet ne possède pas encore de clé de
distribution vérifiée ni de version publique signée.

Le contrôle suivant ne signe, ne publie et n’installe rien. Il nécessite
Python 3.11+ et les outils Android SDK Build Tools 35.0.0 déjà installés.
La valeur `ORION_CERT_SHA256` est une empreinte publique connue à
l’avance, obtenue indépendamment de l’APK candidat, sans séparateurs.
Pour la première publication, omettre `--previous`. Pour une mise à jour,
utiliser le véritable APK de la dernière distribution.

```sh
python3 -B android/tests/verify-apk-update.py \
    --build-tools "$ANDROID_HOME/build-tools/35.0.0" \
    --trusted-cert "$ORION_CERT_SHA256" \
    --previous ./ORION-precedent.apk ./ORION-candidat.apk
```

Le contrôle exige une signature Android valide avec un seul certificat,
le paquet `org.orion.radar`, Android 8 minimum, et un APK non-débogable.
Pour une mise à jour, les certificats doivent être identiques et le code
version doit augmenter. Il imprime un reçu JSON (empreintes du fichier et
du certificat, paquet et version), sans chemin ni donnée privée. Le reçu
n’est ni une attestation de provenance du build ni un essai d’installation.
Aucune rotation de clé n’est prise en charge par ce contrôle.

La CI réutilise le contrôle avant sa mise à jour instrumentée avec deux
APK de test à certificat jetable. Une migration depuis un ancien APK
debug ne devient pas compatible grâce à ce contrôle. Si Android refuse
la mise à jour, ne pas désinstaller : vérifier d’abord que l’export
chiffré des positions existe, et qu’il s’ouvre avec sa phrase secrète
sur une installation de test. Le widget et les préférences ne font pas
partie de cet export.

[Documentation Android : apksigner](https://developer.android.com/tools/apksigner)
et [signature d’applications](https://developer.android.com/studio/publish/app-signing).
