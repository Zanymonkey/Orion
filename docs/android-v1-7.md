# ORION Android · première installation · code 7

La préparation du 30 décembre reprend la branche principale jusqu’à la PR 313 incluse. Les dossiers 3 à 6 sont historiques. La PR 314 est hors périmètre. Ne pas installer les APK de test ni signer les anciens dossiers. Ce guide remplace leurs consignes de diffusion.

## Contrôles de livraison

- Vérifier le commit complet et la réussite du workflow Android APK déclenché par le push de la branche orion/v1-candidate-7. La compilation de distribution porte le code 7. Le test de signature emploie une clé éphémère. Le contrôle de démarrage de la version de distribution et les tests instrumentés du widget doivent réussir sur les émulateurs API 26 et 35. Le contrôle de mise à jour emploie deux versions de test.
- Utiliser uniquement le fichier orion-7-mac-unsigned du workflow réussi. Il contient l’APK non signé et les outils de vérification, aucune clé. Vérifier la référence dans source.txt et l’empreinte de l’APK avec la ligne ORION_UNSIGNED_SHA256 du journal de la même exécution. Le téléchargement GitHub peut exiger une connexion. Ne jamais exécuter de copie d’origine inconnue.
- La première signature et les essais sur téléphone restent à réaliser tant que les résultats ne sont pas confirmés. Un test sur émulateur ne prouve pas une installation réelle.

## Sur le Mac privé

Prévoir Python 3.11 ou plus récent et Android Studio dans Applications, avec Android SDK Build-Tools 35.0.0 (SDK Manager, SDK Tools, Show Package Details). Aucun compte Play ni Gradle local requis pour un APK déjà préparé. Documentation [Android Studio](https://developer.android.com/studio) et [apksigner](https://developer.android.com/tools/apksigner).

1. Décompresser le dossier de préparation. Ouvrir Terminal. Taper `python3 -I ` avec un espace final, glisser le fichier `sign-first-mac.py` dans Terminal puis valider.
2. Comparer le commit et coller l’empreinte publique de l’APK non signé, obtenue indépendamment du ZIP. En cas de doute, arrêter.
3. Seulement lors de la première création de clé ORION, saisir `CREER`. Saisir un mot de passe unique dans les invites locales. L’outil ne remplace aucune clé. Si une clé existe déjà ailleurs, arrêter et la retrouver.
4. Sauvegarder `~/Library/Application Support/ORION/signature/orion-release.p12` hors du Mac sur un support privé chiffré. Conserver le mot de passe séparément. Ne jamais transmettre ces éléments.
5. Le programme contrôle l’alignement, la signature à partir du certificat local, le contenu de l’APK, son identité, sa version et le mode de distribution. Conserver le reçu JSON et transférer seulement `ORION-7.apk` depuis Téléchargements sur le téléphone. Si une version native existe déjà, arrêter pour vérifier la compatibilité et préserver les données. Ne pas désinstaller.

## Essai à effectuer sur Android

1. Installer et ouvrir. Ajouter le widget ORION, changer de volet, contrôler la date du radar.
2. Ouvrir les titres du radar et saisir un terme. Sélectionner « Surveiller ce filtre » pour enregistrer un seul filtre privé et autoriser les notifications si souhaité. La veille locale du radar est indépendante des bulletins éditoriaux. Chaque titre doit être daté, récent (trois heures maximum), publié après activation et associé à une source confirmée. L’absence de correspondance ne valide pas la réception. Le système peut différer une tâche horaire.
3. Activer le mode avion puis rouvrir le radar. Vérifier le cache et son âge. Rétablir le réseau, actualiser, redémarrer puis contrôler la reprise et l’absence de doublon. Une notification doit rouvrir le filtre. Désactiver la veille pour supprimer le filtre et arrêter la tâche.
4. Vérifier l’analyse locale sur historique autorisé et les positions de test, sans portefeuille réel. Les bulletins éditoriaux restent optionnels. La surveillance mondiale automatique des cours et des seuils reste incomplète. Aucun titre de presse ni cours brut TWSE ne doit générer un ordre ou un signal de position.

Consigner seulement les résultats des contrôles. Aucune clé, donnée personnelle ou position dans le dépôt. Une mise à jour ultérieure exigera la même clé, un code supérieur, une comparaison avec l’APK précédent et son propre contrôle de continuité.
