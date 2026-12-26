# Recherche privée hors ligne sur Android

15 décembre 2026. Dans **Recherche d’actifs par nom**, choisir **Importer un registre local**, puis un JSON UTF-8 autorisé au format déjà utilisé par la PWA et l'exporteur privé SEC : objet avec `assets` (nom `name`, `ticker`, `market`, facultatifs `isin`, `cik`), et éventuellement `source` et `updated_at` (date ISO avec fuseau). Limites : 5 Mo, 20 000 entrées, 30 résultats affichés avec nombre total. Recherche insensible à la casse et aux accents, correspondances exactes ticker/ISIN prioritaires, doublons stricts supprimés, marchés distincts conservés. Une identité n’est pas un cours ni une preuve de cotation active.

Le registre reste en mémoire pendant la vie de l'écran ; **Oublier le registre local** efface l'index et les résultats affichés, fermer l'écran impose de réimporter. L'application n'enregistre ni copie, ni URI persistante, ni requête locale, ni donnée dans le dépôt. Le fournisseur de documents Android peut lui-même utiliser son réseau ; choisir un fichier réellement local pour le mode avion. Le bouton Wikidata reste distinct et transmet la recherche uniquement lorsqu'il est choisi ; si le registre est chargé, la touche Recherche du clavier utilise le registre local. Après une correspondance, **Analyser un historique autorisé** ouvre l'analyse existante : sélectionner le fichier de cours correspondant et vérifier l'identité, la devise et la base de prix. Aucun ticker ambigu n'est converti automatiquement en identifiant de position. Aucun nouveau fournisseur, horaire, permission ou service. Les droits d'accès et d'usage du fichier restent à vérifier auprès de sa source ; ne jamais publier le registre privé.

12 contrôles du moteur Java local exécutés sur données fictives (JDK 21, `--release 17`). Tests de lecture JSON et d'affichage ajoutés au test instrumenté API 26/35 ; validation Android en attente. Aucun fichier réel importé et aucun test physique. La CI utilise les runners standard publics gratuits (https://docs.github.com/en/actions/concepts/billing-and-usage), sans nouvel artefact ni augmentation de rétention ; quotas de stockage du compte non accessibles.

Reprise : PR 28 fusionnée au commit fe3eba208cf7ef4a1f59ea5030cfe170aec3d71c après CI Python 49414596121 réussie sur d5f2f5aea0e9979593419154ce00464000e64e00, divergence limitée à data/alerts.json et état de fusion clean. CI Android principale 49414368829 verte (API 26/35, signature de répétition et continuité). Vérifier CI du nouveau candidat et publication radar existante avant toute fusion ; ne pas relancer une exécution active. Signature durable, téléphone physique, historique mondial et couverture des opérations sur titres restent ouverts. Aucune alerte automatique sur clôtures TWSE brutes.

## Export SEC privé compatible Android

15 décembre 2026 : PR 29 fusionnée au commit 7a008362e2dfa1d9aa664c9c59631c7ef2981a01 après CI 49423684041 réussie sur le SHA exact, y compris API 26 et 35. CI principale 49433871038 en cours lors de la reprise. Ne pas la relancer.

Lancer l'export depuis un Mac ou un PC disposant de Python 3, avec la variable d'environnement SEC_CONTACT renseignée localement (jamais dans GitHub), puis `python3 asset_registry.py --output /chemin/prive/registre.json` hors de tout dépôt Git. Transférer le fichier par un moyen privé vers le téléphone, puis l'importer dans ORION. Aucun prix dans ce registre. Une requête par exécution, aucune redirection, aucun transfert du contact à une URL de redirection. Respecter le plafond global SEC de 10 requêtes/s tous appareils confondus : https://www.sec.gov/about/developer-resources ; accès gratuit ne signifie pas droit illimité de redistribution. Ne pas publier les exports.

L'exporteur refuse les champs trop longs ou contenant des caractères de contrôle/format, un CIK invalide, plus de 20 000 entrées ou plus de 5 000 000 octets UTF-8. Il conserve le fichier précédent en cas de refus et ne tronque pas silencieusement le registre. Aucun nouveau fournisseur, permission ou horaire. Sept tests Python locaux réussis sur données synthétiques ; aucun accès SEC réel effectué et aucune garantie de couverture ou de compatibilité d'un registre réel. La CI Python doit être verte avant fusion du correctif. Signature permanente et test physique restent ouverts ; poursuivre les parcours indépendants sans activer d'alerte automatique sur les clôtures TWSE brutes.

## Filtrage par marché et recherche multi-mots (15 décembre 2026)

Dans le registre local uniquement, saisir par exemple `EF @XPAR` pour filtrer les correspondances au marché exactement déclaré (sans distinction de casse ou d’accents). Le filtre ne déduit pas de MIC et un marché inconnu ne retourne aucun résultat. Les mots d’un nom peuvent être saisis dans un ordre différent ; tous doivent figurer dans le nom. Le classement antérieur des correspondances exactes, préfixes et sous-chaînes reste prioritaire. Aucun changement de fournisseur, d’identifiant financier, de stockage ou de permission. La recherche Wikidata reste séparée.

Reprise : PR 23, 24, 29 et 30 confirmées fusionnées ; CI Android main 49433871038 et Python main 49434128686 réussies. Base d3ecc54f0e88537e4e77802b8b5821624c6523f2, aucun PR ouvert au contrôle. 21 contrôles Java locaux (dont 9 nouveaux) réussis sur données fictives avec `javac --release 17`. CI Android du candidat à vérifier avant fusion ; aucun test sur téléphone, aucun registre réel. Signature permanente, couverture des historiques et suivi automatique sécurisé restent ouverts ; aucune alerte automatique sur les clôtures TWSE brutes. Runners publics standard inchangés, quotas du compte non accessibles.

## Export historique OHLC privé sans écraser un fichier valide

15 décembre 2026. Pour convertir un CSV autorisé sur Mac ou Windows avec Python 3, choisir un dossier privé existant hors des dépôts Git :

```sh
python3 import_ohlc_csv.py --symbol "XPAR:TEST" --currency EUR --source "Export autorisé (exemple fictif)" --output "/chemin/prive/historique.json" < "/chemin/prive/cours.csv"
```

Sous Windows PowerShell, utiliser par exemple `cmd /c "python import_ohlc_csv.py --symbol XPAR:TEST --currency EUR --source Fixture --output C:\prive\historique.json < C:\prive\cours.csv"` avec les chemins adaptés. Ajouter `--adjusted` seulement si les quatre prix sont documentés comme ajustés. Transférer le JSON privé puis l'importer dans Analyse technique locale ; confirmer l'identité, le marché, la devise et la base de prix. Aucun téléchargement ni publication de prix.

L'option --output valide et sérialise d'abord le CSV, puis remplace atomiquement le fichier par un temporaire dans le même dossier ; en cas d'erreur de validation ou de remplacement, l'ancienne sortie reste intacte. Le chemin résolu est refusé dans le checkout du script ou sous un répertoire contenant .git, y compris via lien symbolique. Ce contrôle n'est pas une garantie contre une publication manuelle ni une modification concurrente du système de fichiers. Le mode stdout reste compatible ; une redirection shell vers un fichier existant peut le tronquer avant même la validation. Aucun changement de format ni de calcul.

Reprise : PR 31 fusionnée au commit 36a1d3eb8f349218b8057b70710530e1b40c9f16 après CI 49441959283 réussie sur le SHA 18f7bf1ebe475bfeb7e85c61a4ba756fe7cac992 (API 26 et 35, signature et continuité). Divergence limitée aux snapshots publics. CI main 49451246521 en cours lors de la reprise ; ne pas la dupliquer. Le candidat export privé est indépendant : 10 tests Python locaux réussis (5 nouveaux), blobs vérifiés, CI Python à contrôler avant fusion. Pas de nouveau fournisseur, horaire, permission, artefact ou donnée tierce. Aucun test de prix réel, de téléphone physique ni de signature permanente. Poursuivre la liaison explicite entre résultat de recherche et historique autorisé sans assimiler un registre à une cotation. Ne pas activer les alertes automatiques de position sur clôtures TWSE brutes. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; quotas du compte non accessibles.

## Historique lié à une correspondance précise (15 décembre 2026)

Chaque résultat local dont les champs sont compatibles avec une clé littérale `marché:ticker` propose un bouton individuel (ex. `Analyser XPAR:EF`). La clé conserve la casse et les champs déclarés ; aucun MIC n’est déduit. Le CSV préremplit ce titre et exige sa confirmation exacte ainsi que devise et provenance ; un JSON dont le symbole ne correspond pas exactement est refusé avant calcul, association de position et partage widget. La concordance textuelle ne certifie ni cotation, ni devise, ni ajustement ; les vérifier auprès du fournisseur. Si les identifiants diffèrent ou contiennent des caractères non pris en charge, le parcours libre préexistant reste accessible. Pas de conversion automatique ni de donnée persistée par ce lien ; pas de fournisseur ni permission supplémentaire.

Reprise : PR 32 fusionnée au commit 06b8ab8d15623ec6e66b5762afdf168d438f09bd après CI Python 49451564263 verte sur 5287697b972bf84638f3f9cb2a06c4f26d9654c5, sans divergence ni demande de revue. CI principale 49458496676 en attente, Android 49451246521 verte. Douze contrôles Java locaux sur la clé et sa comparaison exacte ; CI Android et test instrumenté d’affichage à vérifier avant fusion. Pas de test physique ni de données réelles. Signature permanente, couverture mondiale et alertes automatiques sécurisées restent ouvertes ; pas d’alerte sur clôtures TWSE brutes. Runners publics standard inchangés, stockage du compte non accessible. Prochaine étape : vérifier la CI puis tester le refus effectif d’un fichier incompatible et le parcours complet avec historique autorisé.

## Validation du parcours d’import lié (15 décembre 2026)

PR 33 intégrée au commit c6e61ab887fd9871a26cceed1773aa9fec5ac28e après CI Android 49458695171 réussie sur a3014325add7a4fbd80938a8296ab66f22ae71da : compilation, signature temporaire, API 26/35 et continuité. CI main 49467215856 en cours, ne pas relancer. PR 23 et 24 déjà fusionnées.

Le test instrumenté supplémentaire utilise le même worker que l’import via URI, avec des flux synthétiques en mémoire : JSON compatible, JSON d’un autre marché après succès, erreur de lecture sans fuite de chemin, puis récupération CSV, contrôle des boutons et navigation vers l’association de position, sans enregistrer de position ni partager dans le widget. Le sélecteur système et le fournisseur de documents ne sont pas traversés par ce test ; le test physique, les données réelles autorisées et la confirmation de partage restent à vérifier. Aucune modification du moteur de calcul, permission, fournisseur, horaire ou signature. Aucun signal automatique sur clôture TWSE brute. CI requise avant fusion ; quotas de stockage du compte non accessibles. Prochaine étape : valider cette CI puis tester le sélecteur réel et la sauvegarde/partage explicite sur un appareil lorsque possible.

## Enregistrement explicite de la position (15 décembre 2026)

PR 34 intégrée au commit c67e3d36524c40265698698ab69ac3a1c9797a6c après CI Android 49467395956 verte sur 2c27a87eac6237f14c00ad8ef4302a116c28e486 (API 26/35, signature et continuité). La divergence avec main ne concernait que data/alerts.json. CI main 49475338853 en cours, ne pas relancer.

Le test de parcours est prolongé avec une position synthétique préexistante, sans clôture : ouvrir l’association ne doit rien enregistrer ; cliquer sur Enregistrer doit préserver titre, devise, quantité, entrée, stop et objectif, puis stocker clôture, date, provenance et empreinte du fichier. Le test vérifie la relecture depuis le stockage local, le calcul hors frais à la clôture, le constat de seuil (pas une alerte automatique) et l’absence de changement de consentement widget. La position de test est supprimée en fin de parcours. Aucun fichier réel, compte, clé ou donnée personnelle. Pas de changement du code de production. Compilation et exécution des nouveaux contrôles à confirmer en CI : SDK Android indisponible localement. Le sélecteur système, le consentement explicite au partage du résumé, l’essai sur téléphone et la signature permanente restent à vérifier. Aucune nouvelle permission, source, tâche planifiée ou alerte TWSE automatique ; quota de stockage du compte non accessible. Reprise : vérifier le SHA de cette PR et les CI exactes, puis compléter le test de partage explicite et le parcours de données autorisées.


## Recherche par clé déclarée — 15 décembre 2026

Le registre local accepte également une clé `marché:ticker` (par exemple
`XPAR:EF`) comme correspondance exacte prioritaire, sans distinction de casse.
La clé est construite avec le même validateur que le bouton d'analyse ;
les recherches antérieures par nom, ticker, ISIN et filtre @marché sont
conservées. Les résultats distincts partageant une clé restent affichés,
sans sélection automatique, dans un ordre déterministe même si le fichier
est réordonné. Le contrôle de l'historique conserve sa comparaison littérale
sensible à la casse. Cette recherche ne certifie pas l'identité ni les prix.

Reprise sur main `1a1cc7d901b57fc02cf783aa020f4aa577962b8b`, PR 23, 24, 48 et 49
fusionnées ; [CI Android PR 48](https://github.com/Zanymonkey/Orion/actions/runs/49568496924),
[CI candidate PR 49](https://github.com/Zanymonkey/Orion/actions/runs/49575457936)
et [CI Android main](https://github.com/Zanymonkey/Orion/actions/runs/49576654708)
réussies. Aucun PR ouvert au contrôle initial. 29 contrôles Java locaux
(dont 8 nouveaux) réussis sur données fictives avec javac --release 17.
Empreintes Git du moteur et du test locaux :
67a41a60719fbc286be53ec8aec2fb981db3cea1 et e0a2a61f37bdfe035f5f4b02e17e362700e11430.
CI Android complète requise avant fusion ; aucun test physique ni registre
réel dans cette session. Pas de nouvelle source, permission, dépendance,
horaire ou rétention ; runners publics standard gratuits selon
https://docs.github.com/en/actions/concepts/billing-and-usage ; quota global
inaccessible. Suite : vérifier le SHA exact du candidat et ses CI, puis
poursuivre les données autorisées et la distribution signée durablement.
Aucune surveillance automatique TWSE brute ; confirmation manuelle par
séance conservée. Clé permanente et téléphone physique non accessibles.

## Clés ambiguës et analyse liée — 15 décembre 2026

Deux entrées distinctes portant la même clé marché:ticker, même si seule
la casse diffère, restent consultables mais ne proposent plus le bouton
d'analyse liée. Le contrôle porte sur le registre entier, pas seulement
les 30 résultats affichés ni le filtre ISIN. Les doublons strictement
identiques restent dédupliqués ; les mêmes tickers sur des marchés
distincts conservent leurs boutons. L'import libre reste disponible après
vérification du titre auprès du fournisseur. Un historique ne contient
actuellement pas d'identifiant ISIN vérifié : un lien par symbole ne peut
pas distinguer deux identités concurrentes. Ce choix conservateur peut
aussi bloquer des alias du même titre jusqu'à correction du registre.

Reprise : main `2f91aaa7ac9315ca72f552e0355069cd1eaa04f5`, PR 52 et 53 fusionnées,
[CI candidate 52](https://github.com/Zanymonkey/Orion/actions/runs/49596068495),
[CI main après isolation](https://github.com/Zanymonkey/Orion/actions/runs/49601146400)
et [CI main après annulation du sélecteur](https://github.com/Zanymonkey/Orion/actions/runs/49603758772)
réussies. Aucun PR ouvert au contrôle initial. 38 contrôles Java locaux
(dont 9 nouveaux) réussis sur données fictives avec javac --release 17 ;
blobs attendus 7710fa90de4a1e5523afe26c4dd2a4a92ff235ef et
d97ce31a546f58694a7e5844732b3e01b6b7afac. Nouveau test d'interface sur
émulateurs à confirmer en CI avant fusion. Pas de nouveau fournisseur,
horaire, dépendance, permission ni rétention. 135 artefacts actifs,
15 352 766 octets au contrôle ; quota global du compte inaccessible.
Runners publics standard gratuits selon
https://docs.github.com/en/actions/concepts/billing-and-usage.
Aucun registre réel, téléphone physique ou clé permanente utilisés.
Suite : contrôler les CI du SHA exact et poursuivre les historiques
autorisés, les alertes et la distribution Android. Aucun signal automatique
sur clôtures TWSE brutes.


## 16 décembre 2026 — recherche locale par émetteur SEC

Dans un registre privé chargé, `CIK=123` recherche exactement le numéro
CIK déclaré, avec ou sans zéros initiaux ; `CIK=0000000123 @XPAR` limite
les résultats au marché déclaré. Un CIK est un identifiant d'émetteur,
pas de titre : les différentes cotations et classes restent distinctes,
aucune sélection automatique, et les clés ambiguës restent bloquées pour
l'analyse liée. La syntaxe explicite CIK= est réservée à cette recherche
locale ; un ticker numérique sans préfixe reste recherché comme auparavant.
Le bouton Wikidata reste distinct. Aucune donnée envoyée par la recherche
locale, aucun fournisseur ajouté. Les numéros ne sont pas vérifiés auprès
de la SEC par cette fonctionnalité.

Reprise sur main `cb88448da8ca504fa2d269726b5110d313a66a73`, PR 77 fusionnée,
[CI Android main 49754237969](https://github.com/Zanymonkey/Orion/actions/runs/49754237969)
réussie (API 26/35, widget et continuité) ; aucune PR ouverte, six workflows
examinés. 50 contrôles Java locaux sur fixtures fictives (12 nouveaux),
absence de recherche CIK reproduite avant correction ; blobs testés :
`d67870eeca4c718140f573fcfa34cde4926ab001`,
`e7df456caa10dd6fe8e535c39b6c1ac04b57e03f` et
`f6a0a35726ffe7f6667df0587818939d240788ef`.
La compilation Android et la CI du candidat restent obligatoires avant
fusion ; aucun registre réel, téléphone physique, clé permanente ou cours
réel testé. Pas de nouvelle licence présumée, permission, dépendance,
horaire ou rétention. 183 artefacts actifs, 22 416 965 octets au contrôle ;
quota global inaccessible. Runners publics standard gratuits selon
https://docs.github.com/en/actions/concepts/billing-and-usage.
Suite : vérifier le SHA exact du candidat et ses CI, poursuivre les données
autorisées, le parcours intégré et la distribution Android durable.
Ne pas activer les alertes automatiques de position sur clôtures TWSE brutes.

## 18 décembre — registre privé TWSE, au-delà des deux pilotes (candidat)

Sur Mac, Windows ou Linux avec Python 3.9+ et la base de fuseaux IANA disponible, exécuter `python3 asset_registry.py --twse --output /chemin/prive/twse-registre.json` (Windows : `python asset_registry.py --twse --output C:\prive\twse-registre.json`). Importer le JSON dans **Recherche d’actifs par nom → Importer un registre local** sur Android, puis rechercher par nom publié (souvent en chinois), ticker conservant les zéros initiaux, ou clé XTAI:ticker. Le même format est utilisable par la recherche privée PWA. Aucun contact SEC requis pour TWSE ; la commande SEC précédente reste inchangée. Un appel manuel, aucune nouvelle tâche. Source officielle [11549](https://data.gov.tw/en/datasets/11549), date de séance et empreinte CSV conservées dans la provenance, date de génération distincte. Le fichier ne contient ni prix, ni devise, ni type de titre, ni garantie de cotation active. Tous les codes présents dans un snapshot valide sont recherchables, pas seulement 2330 et 2317 ; cela n'élargit pas les deux pilotes de prix vérifiés ni les alertes automatiques. Ne pas publier le fichier. Refus des séances futures, antérieures au 23 mai 2017, dates mixtes, doublons, schémas et noms invalides, dépassement des bornes ; ancienne sortie préservée en cas d'échec. Pas d'inférence de devise, conversion ou ajustement. Un snapshot ancien reste daté et ne doit pas être pris pour un registre courant. Tests Python synthétiques ajoutés ; vérifier CI exacte avant fusion. Pas de test réseau réel ni d'import Android physique dans ce lot.

## 18 décembre — fixture commune Android et PWA (candidat)
Le test de compatibilité utilise désormais le vrai exporteur Python 11549 sur un CSV entièrement fictif (1 401 identités, noms synthétiques, ticker `0050` conservé, aucun cours dans le JSON). Le même générateur alimente les tests Node et le test APK, sans réseau ni fichier réel. Android vérifie le nom chinois, la provenance déclarée, le nombre total et la limite d'affichage, l'ouverture de l'import autorisé pour un instrument non pilote sans déduire TWD, le maintien des routes pilotes et l'oubli du registre. Ceci ne vérifie pas le sélecteur physique, ni les droits ou devises de nouveaux titres. La fixture est temporaire, hors du checkout, et copiée uniquement dans les assets du test APK non distribué. Les CI exactes sont requises avant fusion.

Le premier test sur API 26 a révélé que le lecteur de registre ne supportait pas le décalage `+00:00` avec microsecondes de l'exporteur Python. Correction candidate du lecteur (pas du fichier exporté) : normaliser l'instant avec le décalage explicite, sans tronquer la fraction ni accepter une date sans fuseau. Tests sur les deux API requis avant fusion. Les dates restent déclaratives, pas une preuve de cotation ou de fraîcheur.


## 18 décembre — validation civile du registre PWA (candidat)
Le navigateur peut normaliser une date civile impossible (par exemple 30 février) avec Date.parse. La PWA vérifie maintenant le calendrier grégorien, l'heure, les secondes et le décalage explicite (maximum ±18:00), avant d'accepter un horodatage ISO complet à quatre chiffres avec jusqu'à neuf chiffres fractionnaires. La chaîne originale est conservée, sans arrondi ni conversion, y compris les microsecondes Python. Une date absente reste autorisée ; une date déclarée mal formée est refusée. Les anciens formats non conformes (par exemple sans secondes) doivent être corrigés à la source ou réexportés ; aucun effacement automatique du registre. Ceci n'est pas une preuve d'authenticité ou de fraîcheur. Cache PWA version 17, aucun changement Android, réseau ou stockage. Tests hors ligne, CI Python/Node exacte requise ; aucun navigateur physique testé.


## 21 décembre — recherche combinée nom et identifiant (candidat)

Sur le registre local déjà chargé, saisir par exemple `énergie EF @XPAR` ou `énergie XPAR:EF` : les mots du nom et les identifiants exacts déclarés peuvent être combinés. Les correspondances de nom antérieures restent prioritaires ; aucun identifiant partiel supplémentaire, aucun marché inféré, aucune sélection automatique. La recherche CIK= reste distincte. Un filtre ne lève jamais une ambiguïté dans le registre entier. La recherche Wikidata reste séparée et volontaire. Aucun changement de source, de stockage, de calcul ou d’autorisation de suivi TWSE.

Reprise sur main `d02eb371ba7eebf0f67f17c2dfe4b7e952b829b4`, #199 déjà fusionnée. [CI candidate 50795747016](https://github.com/Zanymonkey/Orion/actions/runs/50795747016) et [CI main 50799192827](https://github.com/Zanymonkey/Orion/actions/runs/50799192827) réussies, étapes API 26/35, widget, signature jetable et continuité vérifiées. Aucun PR ouvert au relevé initial. Défaut de recherche combinée reproduit avant correction ; 14 contrôles Java locaux sur les fichiers exacts (fixtures fictives), test de rendu de la route d’analyse ajouté, CI Android requise avant fusion. Pas de test physique ni de registre réel ; Git direct DNS indisponible, Gradle/ADB absents localement.

Six workflows relus, 325 artefacts au relevé, quota global inaccessible ; runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiées. Bulletin Radar à 12:02 UTC (quatre sources sur cinq, SEC 40 entrées, TWSE 18415 valide, délai GlobeNewswire jusqu’à 22:29:48 UTC). Dernière exécution planifiée Radar 50766623233 à 09:08 UTC, TWSE indépendante 50313797202 le 18 décembre ; cadence irrégulière. Aucun achat, nouveau fournisseur, horaire, permission ou dépendance. Candidat code 6 inchangé, [CI exacte push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie ; signature durable et essai physique non démontrés. Suite : vérifier la CI de ce candidat main avant fusion, puis poursuivre le parcours historique lié et la livraison privée code 6. V1 non livrée.


## 21 décembre — recherche avec marché à plusieurs mots (candidat main)

Reprise sur main `b68d2fa00b343ead50f1a4db560f55ef71be8117`, #200 déjà fusionnée. [CI candidate 50805610574](https://github.com/Zanymonkey/Orion/actions/runs/50805610574) et [CI main 50810244569](https://github.com/Zanymonkey/Orion/actions/runs/50810244569) réussies sur SHA exact (API 26/35, widget, signature jetable et continuité). Aucun PR ouvert au relevé, six workflows relus.

La recherche mixte locale accepte désormais un libellé de marché littéral à plusieurs mots suivi du ticker et accompagné d'un nom, par exemple `Fiction NYSE American:FA` (identité fictive). La clé complète doit correspondre aux limites de mots ; le filtre de marché, les autres termes, le classement antérieur et le blocage des identités ambiguës restent inchangés. Aucun accès réseau, nouveau fournisseur ni assimilation à un cours. Régression reproduite sur le code exact de main (échec du contrôle 15), puis 27 contrôles Java locaux réussis (13 nouveaux) sur données synthétiques ; blobs comparés aux empreintes des fichiers compilés. CI Android complète requise avant fusion ; Git direct DNS indisponible, Gradle et ADB absents localement. Pas de test physique ni de données réelles importées.

Radar du 21 décembre à 12:02 UTC : 211 entrées dans le JSON, 4/5 sources accessibles, SEC 40, TWSE 18415 valide, TPEX trois codes ; GlobeNewswire délai jusqu'à 22:29:48 UTC. Dernière publication planifiée Radar [50766623233](https://github.com/Zanymonkey/Orion/actions/runs/50766623233) à 09:08 UTC, cadence irrégulière. Dépôt public, 323 artefacts recensés, quota global inaccessible ; licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire ni rétention ajouté.

Distribution code 6 inchangée, SHA `73175a65cc78af1fb262879b4c39546b67416c4a`, [CI exacte 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie et étapes vérifiées. Aucune release GitHub, aucune nouvelle preuve de signature durable ni essai physique ; signature sur poste privé approuvé et test physique restent nécessaires. Aucun dossier concurrent. Pas d'alerte automatique sur clôtures TWSE brutes. Suite : vérifier CI exacte du candidat, puis poursuivre le parcours historique autorisé et positions ; V1 non livrée.


## 21 décembre — contrat commun historique vers position (candidat main)

Reprise sur main `2c0352cdf12eda3c17c2d8e3068e9cb369fce8d8`, #201 déjà fusionnée. CI push candidate [50816886923](https://github.com/Zanymonkey/Orion/actions/runs/50816886923) et main [50819589992](https://github.com/Zanymonkey/Orion/actions/runs/50819589992) réussies, toutes étapes vérifiées, API 26/35, widget, signature jetable et continuité. Aucun PR ouvert au relevé initial (REST), six workflows relus. Les tests de recréation de PositionsActivity après consommation ou annulation sont déjà présents dans RuntimeSmoke, donc pas de doublon.

Le registre et les historiques restent capables de décrire un marché à plusieurs mots, mais le format existant des positions impose 1–16 caractères ASCII pour la place et 1–32 pour le symbole, séparés par un deux-points. Auparavant le bouton d'association pouvait être activé pour un historique brut que PositionsActivity refusait ensuite. L'analyse conserve les données descriptives, indique la limite du format, et ne propose plus cette association impossible. Le stockage, la saisie et la route d'import partagent la même validation ; seule la casse ASCII est normalisée, sans alias implicite ni conversion Unicode vers un autre titre. Aucun élargissement de format, modification de calcul, restriction de devise ou activation d'alerte TWSE brute. 35 contrôles Java locaux sur les fichiers exacts HistorySelection et PositionCurrencyCheck, dont 18 nouveaux, réussis avec JDK --release 17. Tests instrumentés JSON, CSV, refus direct de route et récupération de l'interface ajoutés ; CI Android intégrale requise avant fusion. Git direct DNS indisponible, Gradle/ADB absents localement. Pas de test physique ni de données réelles importées.

Radar du 21 décembre 12:02 UTC : 211 entrées, 4/5 sources accessibles, SEC 40, TWSE 18415 valide, TPEX trois codes distincts ; délai GlobeNewswire jusqu'à 22:29:48 UTC respecté. Dernier Radar planifié [50766623233](https://github.com/Zanymonkey/Orion/actions/runs/50766623233) à 09:08 UTC ; cadence irrégulière. 321 artefacts recensés, quota global inaccessible ; licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire ni rétention ajouté.

Distribution code 6 inchangée, SHA 73175a65cc78af1fb262879b4c39546b67416c4a, [CI exacte push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie et étapes vérifiées. Aucune release GitHub, signature durable et essai physique non démontrés ; aucun dossier concurrent. Suite : vérifier CI exacte du candidat, puis poursuivre le parcours historique autorisé et positions ; signature locale sur poste privé approuvé et essai physique nécessaires. V1 non livrée.


## Confidentialité du champ de recherche (26 décembre 2026)

Le champ de recherche n’est pas sauvegardé dans l’état d’activité et, sur Android 8 (API 26) et suivants, demande au clavier de ne pas apprendre les termes et au système de ne pas privilégier ce champ pour le remplissage automatique. La touche Recherche conserve son action locale ; le bouton Wikidata reste le choix explicite de recherche externe. Ces indicateurs sont des demandes au système, pas une garantie : un clavier ou service de saisie tiers peut accéder au texte ou ignorer la demande. Utiliser un clavier de confiance ; aucun changement de permission, aucune donnée privée dans GitHub. Les tests instrumentés contrôlent les indicateurs avant et après recréation, pas le comportement d’un clavier tiers.
