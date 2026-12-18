# Cahier des charges : ORION indépendant à l’exécution

**Objectif Android : 31 décembre 2026.** Les fonctions utilisées au quotidien ne
doivent exiger ni ChatGPT, ni Dot, ni compte OpenAI, ni clé d’API payante. Ces
outils servent uniquement au développement. Aucune dépense supplémentaire, ni
contournement des règles d’accès, ni donnée ou secret privé dans le dépôt
public. Les fonctions existantes doivent rester utilisables.

## Architecture et critères d’acceptation

| Module | Exigence vérifiable | État |
| --- | --- | --- |
| Collecte | Des tâches documentées collectent finances et actualités depuis des sources gratuites et autorisées, appareil éteint lorsque la tâche est hébergée. Chaque source a une provenance, un délai, une limite de taille et un état de santé. | Radar RSS sur GitHub Actions et contrôle TWSE séparé ; historique autorisé et autres marchés à étendre. |
| Analyse locale | À fichier identique, les calculs des stratégies, zones d’achat, stops et objectifs donnent le même résultat en mode avion, sans LLM. Les unités, devises, dates et ajustements sont explicites. | Moteur Java local, import OHLC et parité Python testés ; pas de calcul construit sur un cours périmé, non ajusté ou de devise non vérifiée lorsqu’il exige ces propriétés. |
| Positions | Surveille automatiquement les seuils sur des positions stockées sur l’appareil, avec titre, devise et type de prix concordants. Un cours obsolète, une source incompatible ou une panne ne produit pas un nouveau signal. Aucun ordre. | Suivi privé et observations sur clôtures importées ; surveillance automatique à livrer. |
| Repli et fraîcheur | En cas de panne, continuer les autres fournisseurs ; ne substituer un fournisseur de prix que si titre, devise, unité, séance et ajustement sont compatibles. À défaut, afficher le dernier résultat valide avec sa date ou indiquer son absence. | Cache natif des flux publics ; repli sur le dernier cache pour le radar. Secours TWSE 11548 descriptif pour 2330, sans substitution aux positions ; copie locale descriptive 11549 à deux emplacements (candidat 16 décembre), à valider sur Android. Aucun fournisseur indépendant de secours certifié. |
| Reprise | Une interruption ne détruit pas le dernier état valide ; reprendre à la prochaine exécution, sans doublon ni obligation de relancer via ChatGPT. | Publication atomique du cache radar, reprise par le cron existant et déduplication d’articles par lien ; pas de promesse de continuité si l’hébergeur s’arrête. |
| Notifications et widget | Android affiche et notifie sans ChatGPT. En mode avion, afficher le cache et sa fraîcheur ; le planificateur Android peut différer les tâches. Ne jamais présenter le silence comme preuve d’absence d’alerte. | Widget système et notifications locales sur flux public présents ; produire automatiquement les alertes pour tous les parcours reste à faire. |
| Tests de panne | Tester sans accès externe : source lente, réponse invalide, panne partielle et totale, absence de cache, interruption et récupération. Vérifier les écrans et le widget par test Android. | Tests déterministes du radar et du libellé de fraîcheur ; étendre à la chaîne de cours et de surveillance. |

### Limites d’autonomie

Le calcul et la consultation des données déjà stockées restent locaux.
L’actualisation de données requiert Internet et un fournisseur disponible.
Le radar public est hébergé via l’automatisation GitHub existante, pas via
ChatGPT ; ce n’est pas un service garanti en continu. Les fichiers d’alertes
publiques sont consommés par Android sans Dot, mais leur mise à jour
automatique n’est pas assurée par le collecteur RSS. Les dates de dernière
collecte réussie sont distinctes des heures de vérification et des dates
de publication des nouvelles. Aucune donnée de positions n’est publiée.

### 15 décembre — état local des notifications publiques

CI de référence : [Android API 26 et 35](https://github.com/Zanymonkey/Orion/actions/runs/49639892991) sur `abc0ee8b0052c45ff881e293538c6d6741e1c6ae`. Les tests de signature à clé jetable, installation, widget et continuité ont réussi ; aucun essai physique ni certificat permanent.

Un curseur local de consentement ou de dernière publication absent, illisible, de type incorrect, inversé ou futur bloque les notifications sans faire échouer le bulletin valide. Aucun rejeu ni réparation implicite. L’écran indique de vérifier l’horloge puis de désactiver et réactiver l’option ; la réactivation volontaire ignore les publications antérieures. Les seuils de fraîcheur et le comportement de non-rejeu sont inchangés. Cette modification ne déclenche aucune alerte de position, notamment TWSE.

39 contrôles Java locaux sur la politique, dont 12 nouveaux ; test Android de corruption et récupération ajouté à la CI existante, à valider avant fusion. Pas de nouvelle permission, dépendance, source ou tâche. Prochaine reprise : vérifier la CI exacte du candidat, puis données autorisées, distribution signée et validation physique. Pas de nouvelle licence présumée ; aucun jeu de données publié.

Si le bulletin conservé contient plusieurs nouvelles alertes prioritaires
admissibles, Android ne publie qu’une notification récapitulative, en local.
Le nombre concerne uniquement les entrées prioritaires retenues dans ce
relevé ; les autres restent consultables dans le bulletin. Jusqu’à trois
titres distincts sont affichés, classés par publication décroissante puis
par identifiant. Le curseur est enregistré à la date de publication la
plus récente avant la notification et un nouvel identifiant à une date
déjà vue dans un bulletin ultérieur ne déclenche pas de rejeu. Aucun
changement de consentement, confidentialité sur écran verrouillé, canal,
fréquence, source ou limites du cache.

### 15 décembre — dates TWSE et tests de comparabilité

Reprise sur main `b7b641a1e0f25e71a056fde6d5952f2eab2bce58`, PR 61 et 62 fusionnées ; [CI Android principale 49650621426](https://github.com/Zanymonkey/Orion/actions/runs/49650621426) réussie. Aucun PR ouvert au contrôle initial. Les deux exports officiels 11549 et 11548 utilisent désormais le même parseur strict de date ROC sur sept chiffres. Une date civile impossible produit un refus explicite ; les règles de fraîcheur et de secours restent inchangées. Les quatre contrôles de comparabilité, auparavant exécutés uniquement avec un fichier externe, sont replacés dans la suite synthétique ordinaire ; ajout de cas de marqueurs, affichage, années bissextiles et formats invalides. Une variation numérique n'est pas une preuve de couverture des opérations sur titres. Aucune activation automatique des alertes TWSE, aucune extension de fournisseur.

Les deux suites Java ciblées ont réussi localement sur les quatre fichiers exacts (fixtures synthétiques, aucune donnée tierce). CI Android complète requise avant fusion. Aucun SDK local, appareil physique ou certificat permanent testé. Aucun achat, permission, dépendance, horaire ni rétention supplémentaire. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; quota global du compte inaccessible. Suite : vérifier CI exacte du candidat, poursuivre données autorisées, distribution Android et validation physique.


### 17 décembre — export privé des historiques Android

Reprise sur main après fusion #111 `30b9f5b30fc3ba16bcbf3f3b098fabbefaffd2b9`. [CI exacte 50094104189](https://github.com/Zanymonkey/Orion/actions/runs/50094104189) réussie sur SHA `3bcbb3cde79959b607c393ee14a1d5890bf2929b` (API 26/35, widget, signature jetable et continuité de mise à jour). [CI main précédente 50093763573](https://github.com/Zanymonkey/Orion/actions/runs/50093763573) réussie. Six workflows relus, aucun autre PR ouvert au relevé après fusion. Candidat : export JSON explicite du tampon local validé via le sélecteur système, sans positions ni secrets, sans réseau ni nouvelle permission ; même contrat descriptif que l’import, borne partagée de deux workers sans file d’attente et délai d’interface de 15 s. Un fournisseur bloqué peut ignorer l’interruption : fichier non confirmé et nouveau nom requis. Tests instrumentés ajoutés, CI exacte requise. Git direct DNS indisponible ; aucun test Android local ni physique revendiqué.

241 artefacts actifs / 32 761 550 octets ; quota global du compte inaccessible. Gratuité des runners publics standard https://docs.github.com/en/actions/concepts/billing-and-usage et licence du jeu 11549 https://data.gov.tw/en/datasets/11549 revérifiées. Aucun achat, nouveau fournisseur, horaire, permission ou dépendance. Candidat distribution code 4 gelé sur fusion #100 ; pas de dossier concurrent, pas de relance de signature ni de certificat permanent testé. Alertes automatiques TWSE brutes désactivées. Suite : vérifier la CI exacte du candidat, tester le sélecteur d’export réel si possible, puis poursuivre la collecte durable autorisée et les parcours financiers privés.


### 17 décembre — rapprochement des historiques privés

Reprise sur main `aa360e50706f2d27fb519d13ec1327c9517a8fd3`, #112 déjà fusionnée. CI Android candidate [50107537323](https://github.com/Zanymonkey/Orion/actions/runs/50107537323) et main [50111431415](https://github.com/Zanymonkey/Orion/actions/runs/50111431415) réussies selon GitHub ; aucun PR ouvert au relevé. Six workflows relus. Candidat : fusion hors ligne, explicite et bornée de fichiers JSON descriptifs TWSE Android/Python du même titre, dédoublonnage des seules séances identiques, refus des conflits et écriture privée atomique, sans positions. Tests synthétiques ajoutés à la suite Python existante. Pas de modification de l'APK ni de la signature code 4, aucun signal automatique TWSE. Aucun nouvel horaire, achat, permission, dépendance, fournisseur ou prix publié. Git direct DNS indisponible ; CI exacte requise. 243 artefacts actifs / 32 868 753 octets au relevé, quota global inaccessible ; runners publics standard https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiés. Suite : vérifier la CI Python du candidat puis poursuivre l'intégration privée et la collecte durable ; aucun appareil physique ni certificat permanent testé.

Première CI [50120375136](https://github.com/Zanymonkey/Orion/actions/runs/50120375136) : trois échecs du test de conflit (les fixtures partageaient les mêmes objets de séance). Correction des fixtures indépendantes, sans affaiblir les assertions ; ajout d’un refus de perte de précision lors de la conversion d’un entier en double et du test correspondant. Nouvelle CI exacte requise.


### 17 décembre — rapprochement des archives partielles (candidat)

Reprise sur main `d5cc14d6e67f807e0ba6c71246232f7a4da31bc8`, PR 113 fusionnée ; [CI Python main 50120574564](https://github.com/Zanymonkey/Orion/actions/runs/50120574564) réussie. Aucun PR ouvert au relevé ; six workflows et exigences relus. Candidat : compléter hors connexion un export Android/Python déjà complet par un dossier privé v3 même inférieur à 15 séances, avec les mêmes contrôles de conflits et une sortie toujours importable (15 à 2 000 séances). Refus de la perte de précision dès l'export v3. Tests synthétiques ajoutés ; CI exacte requise. Aucun achat, nouvelle fréquence, requête, fournisseur, permission ou dépendance. 243 artefacts actifs / 32 995 803 octets, quota global inaccessible ; licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité des runners standard publics https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Git direct DNS indisponible. Code 4 gelé ; aucune relance de signature, aucun téléphone physique ni certificat permanent testé. Alertes automatiques TWSE brutes désactivées. Suite : vérifier la CI exacte puis poursuivre l'intégration privée et la collecte durable autorisée. La CI Python ne se déclenche pas actuellement sur une modification isolée de merge_twse_history.py : corriger le filtre lors d'une prochaine modification autorisée des workflows.


### 17 décembre — couverture CI et chemins d’archives privés (candidat)

PR 114 fusionnée après CI Python [50132575448](https://github.com/Zanymonkey/Orion/actions/runs/50132575448) et Android [50132574827](https://github.com/Zanymonkey/Orion/actions/runs/50132574827) réussies au SHA exact `9deecd4729be1c4dc0576d26259d39075c732e92` (émulateurs API 26/35, widget, signature jetable et continuité). Fusion `4219379d9edfd13b86db45da0573bfbf3db652d5`. Six workflows relus, PR 23/24 déjà fusionnées. Candidat : inclure les dépendances TWSE manquantes dans le filtre de la CI Python existante, tester le filtre et refuser les dossiers d’archives symboliques ou internes au checkout, même sans métadonnées Git. Pas de modification de l’APK de distribution code 4, aucun signal automatique, achat, horaire, permission, dépendance ou fournisseur. Git direct DNS indisponible ; CI exacte requise. 244 artefacts actifs / 33 182 940 octets recensés, quota global inaccessible ; licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité des runners standard publics https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Prochaine reprise : vérifier CI exacte et poursuivre la collecte durable privée. Aucun test physique ni certificat permanent.


### 17 décembre — prévalidation de la collecte privée (candidat)

Reprise sur main `8aea59365036b35e58018e35a37a12c5fbfbec78` après fusion #115. CI exacte Python [50143917948](https://github.com/Zanymonkey/Orion/actions/runs/50143917948) et Android [50143917866](https://github.com/Zanymonkey/Orion/actions/runs/50143917866) réussies ; CI Python main [50155487700](https://github.com/Zanymonkey/Orion/actions/runs/50155487700) réussie, Android main [50155487526](https://github.com/Zanymonkey/Orion/actions/runs/50155487526) en cours au relevé. Six workflows relus, aucun PR ouvert après fusion. Candidat : refuser les destinations privées incompatibles avant le réseau et à l’écriture, et les archives non régulières sans lecture, avec tests synthétiques sur les deux modes. Aucun achat, permission, dépendance, horaire, source ou publication de cours. 246 artefacts actifs / 33 620 762 octets ; quota global inaccessible ; licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité des runners publics standard https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Git direct DNS indisponible ; CI exacte requise. Distribution code 4 gelée, aucune relance de signature, aucun téléphone physique ni certificat permanent testé. Alertes automatiques TWSE brutes désactivées. Suite : vérifier les CI exactes, poursuivre la collecte durable et les parcours financiers locaux.


### 17 décembre — inventaire privé des séances (candidat)

Reprise sur main `e4373f43ca634850f46a8eb397e66a0f8988499a`, dernière publication publique de bulletin distincte du chantier ; PR 116 fusionnée, [CI Python main](https://github.com/Zanymonkey/Orion/actions/runs/50155755787) et [CI TWSE main](https://github.com/Zanymonkey/Orion/actions/runs/50155755766) réussies sur `96c7af45afcddf06a6cb981becd0df6b94f43104`. [CI Android main précédente](https://github.com/Zanymonkey/Orion/actions/runs/50155487526) réussie. Aucun PR ouvert au relevé ; six workflows relus. Candidat : bilan local sans export, sans réseau, sans prix des deux stocks de séances v3 ; chaque titre reste isolé, le seuil de 15 et les contraintes de confidentialité restent inchangés. Refus du marqueur Git symbolique cassé. Quatre nouveaux tests synthétiques, CI exacte requise. 247 artefacts actifs / 33 916 369 octets, quota global inaccessible ; licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité runners publics standard https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Git direct DNS indisponible. Aucun achat, permission, dépendance, horaire, source ni publication de cours. Code 4 gelé ; aucune relance de signature, aucun téléphone physique ni certificat permanent testé. Alertes automatiques TWSE brutes désactivées. Suite : vérifier les CI exactes puis poursuivre l'intégration financière et la collecte durable privée. Le stock réel de séances demeure non vérifié.


### 17 décembre — collecte native descriptive optionnelle (candidat)

PR 117 fusionnée après CI Python [50166513636](https://github.com/Zanymonkey/Orion/actions/runs/50166513636) et Android [50166513784](https://github.com/Zanymonkey/Orion/actions/runs/50166513784) réussies sur SHA `b3e6248de6118cb51f997e3184b3165c1b8a94c0` ; API 26/35, widget, signature jetable et mise à jour. PR 23 et 24 déjà fusionnées. Reprise main `97eb1294d3e43034ef5a8d8f6891ee0fe11044ec`. Six workflows relus ; aucun autre PR ouvert au relevé. Candidat : collecte native opt-in des deux archives TWSE dans le job public existant, une requête maximum par jour ouvré après 15 h 37 Taipei, aucune alerte automatique ni position, tests instrumentés synthétiques, aucune publication de cours. 248 artefacts actifs / 34 153 339 octets ; quota global inaccessible ; licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité runners publics standard https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, nouveau fournisseur ni relance de signature. Code 4 gelé ; aucun téléphone physique ni certificat permanent testé. Suite : vérifier CI exacte et revoir les résultats de la collecte et de l'analyse locale ; tester le parcours réel sur appareil seulement lorsqu'il est accessible. Ne pas déclarer la V1 livrée.


### 18 décembre — parcours collecte automatique vers analyse locale (candidat)

Reprise main après fusion #118 `ea1cad2750454e5b08ffec9a60e7c89239df3faa`. CI exacte du candidat [50177966854](https://github.com/Zanymonkey/Orion/actions/runs/50177966854) réussie sur `abeb5feb97e64cd48a87dc85eaf27f65127a21d2` (API 26/35, widget, signature jetable et continuité). Seuls les bulletins publics avaient évolué depuis la base de cette PR ; fusion sans conflit. CI main [50188100276](https://github.com/Zanymonkey/Orion/actions/runs/50188100276) en cours au relevé, aucune relance. Six workflows et exigences relus, aucun PR ouvert au relevé. Candidat : actualiser l’état de l’analyse locale pendant la collecte en arrière-plan, gérer l’effacement sur API 26 par suppression explicite des clés, tester le parcours synthétique de bout en bout. Le résultat d’analyse déjà affiché reste un instantané. 250 artefacts actifs / 34 468 776 octets au relevé, quota global inaccessible. Licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité runners publics standard https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, nouveau fournisseur ni relance de signature. Code 4 gelé ; aucun téléphone physique ni certificat permanent testé. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du candidat et main, poursuivre les parcours d’analyse et couverture autorisée. V1 non livrée.


### 18 décembre — volet système de suivi des archives TWSE (candidat)

PR #119 fusionnée sur `d61649c082fdf7370d146b0b7a332dc2a00385d5` après CI exacte [50188326206](https://github.com/Zanymonkey/Orion/actions/runs/50188326206) réussie (API 26/35, widget, signature jetable et mise à jour). CI main précédente 50188100276 réussie. Six workflows relus, aucun PR ouvert au relevé après fusion. Candidat : ajouter un septième volet Android facultatif, Collecte TWSE, désactivé par défaut avec consentement typé distinct pour préserver les six volets existants et les anciennes préférences. Affiche uniquement les nombres et dates de dernière séance des deux historiques locaux, le seuil de 15 et l’état de l’option automatique ; pas de prix, position, plan ou alerte. Les dates ne prouvent pas la fraîcheur ni la continuité ; les archives invalides restent isolées. Rendu après lecture manuelle, effacement, changement volontaire de réglage et tâche existante. Tests Java et instrumentés synthétiques ajoutés ; CI exacte requise. 252 artefacts actifs / 34 902 387 octets au relevé (pagination), quota global inaccessible ; licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, nouveau fournisseur ni donnée réelle publiée. Git direct DNS indisponible. Code 4 gelé ; aucune relance de signature, aucun téléphone physique ni certificat permanent testé. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte et rendu compact du volet, poursuivre couverture autorisée et parcours financiers locaux. V1 non livrée.
