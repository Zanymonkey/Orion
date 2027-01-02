# Mises à jour privées depuis Android

Le premier réglage se fait sur le Mac qui a signé ORION 7. Le Mac doit ensuite être réveillé avec la session de l’utilisateur ouverte, le trousseau accessible et la synchronisation active. Aucune signature dans GitHub. Aucun serveur local ni port entrant. Le téléphone confirme chaque installation. Les versions 7 et 8 déjà préparées conservent leurs identités.

## Première activation

Utiliser le ZIP privé d’activation vérifié, Python 3.11 ou plus récent, Android Studio et les Build Tools 35.0.0 existants. Les outils de compilation Apple sont nécessaires pour lier le programme au trousseau. Si le Mac les demande, lancer `xcode-select --install` puis reprendre après leur installation. Conserver dans Téléchargements l’APK signé ou le reçu de la dernière version, 7 ou 8. Vérifier l’empreinte publique du ZIP avant sa première exécution.

Dans le sélecteur, choisir le dossier parent privé synchronisé avec le téléphone. Cela peut être Mon Drive sur Drive pour ordinateur, OneDrive, Dropbox ou un dossier synchronisé entre ses propres appareils. Ne pas choisir un dossier partagé. Toute personne pouvant y écrire peut demander la signature d’une archive qualifiée. Garder ce dossier accessible hors connexion sur le Mac. La clé reste dans Application Support. Le mot de passe est demandé dans Terminal et enregistré dans le trousseau du Mac pour le programme compilé localement. Aucune clé, aucun mot de passe ou reçu personnel ne doit figurer dans le dossier synchronisé. Conserver la sauvegarde chiffrée de la clé.

Si la dernière version préparée est la 7, l’activation inclut la 8 d’origine vérifiée. Si la 8 a déjà été préparée sur ce Mac, le relais recopie son APK signé vérifié depuis Téléchargements s’il existe, puis attend une version supérieure. La préparation ne prouve pas l’installation sur le téléphone.

## Sur le téléphone

1. Déposer le ZIP officiel complet, par exemple `ORION-9.zip`, dans `ORION/A-signer`. Garder son nom exact sans le décompresser. Ce dépôt autorise la signature de cette version.
2. Attendre la synchronisation. Toutes les deux minutes, le relais vérifie le dernier numéro demandé. Consulter `ORION/etat.txt` puis ouvrir le nouvel APK dans `ORION/Installer`.
3. Confirmer « Mettre à jour » dans Android. Garder l’installation existante en cas de refus. Vérifier aussi le widget et les alertes sur le téléphone.

Les versions ultérieures requièrent un accès aux métadonnées publiques de GitHub. En cas d’indisponibilité, le relais réessaie sans dégrader les contrôles. Retirer un ZIP invalide du dossier A-signer avant d’en déposer un autre. Un changement de permissions, d’outils, de chemin Python, de Mac ou de trousseau peut nécessiter un nouvel examen. Conserver le ZIP d’activation vérifié pour les commandes de gestion.

## Commandes du Mac

Depuis le dossier contenant le ZIP d’activation, utiliser `python3 -I ORION-Relais.zip status` pour voir l’état. Avec `stop`, arrêter le relais. Avec `start`, le relancer. Avec `forget`, arrêter le service et supprimer son entrée du trousseau, tout en conservant la clé. Cette révocation requiert un réappairage. Ne jamais supprimer la clé originale ou désinstaller ORION pour corriger une erreur.

## Qualification des versions 9 et suivantes

Intégrer les changements produits sur main après revue et tests. Créer une nouvelle branche orion/v1-candidate-N depuis ce main et lui ajouter un unique commit ne modifiant que le nouveau fichier android/phone-release.txt qui contient N, un entier supérieur aux versions déjà utilisées. Ne jamais fusionner ce marqueur dans main. N’activer qu’une seule version par numéro et figer chaque branche remise. Le workflow Android exécute les essais sur les deux API, la répétition de signature jetable et le contrôle du pont macOS. Attendre le succès complet du push du propriétaire et contrôler le SHA, la branche et le digest de l’artefact orion-N-mac-unsigned. Transmettre en privé l’archive exacte, renommée ORION-N.zip sans la recompresser, avant expiration de l’artefact. Elle contient uniquement l’APK non signé, source.txt et run.txt. Ne jamais utiliser un APK debug.

Le relais vérifie notamment que le commit ajoute seulement le marqueur par rapport à main, que l’empreinte de l’archive correspond à l’artefact, que l’application et les permissions sont attendues et que l’APK obtenu porte le certificat existant. Les contrôles reposent sur l’intégrité du compte propriétaire, du code intégré, du poste et du dossier privé. Une compilation, un commit quelconque ou une publication d’actualité ne déclenchent pas la signature. Aucun ordre de bourse ni accès aux données de portefeuille n’est concerné.
