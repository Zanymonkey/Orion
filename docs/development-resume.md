# Reprise du jalon Android ORION

Ce dépôt est public : aucun portefeuille, export de cours tiers, identifiant ni donnée personnelle ne doit y être ajouté.

1. Lire les branches distantes, les PR ouvertes et les exécutions Android avant de reprendre. La branche de travail `orion/android-public-alerts` isole notifications, fraîcheur du widget et conversion CSV de `codex/android-portfolio-widget`, qui reste distincte. Ne pas travailler sur la même branche simultanément ni forcer ses références.
2. Examiner le dernier commit et son exécution **Android APK**. En cas d’échec, corriger la cause et relancer par une modification testée dans la branche, sans désactiver les tests. Ne pas annoncer une validation sur téléphone à partir de l’émulateur.
3. Quand la CI est verte, comparer de nouveau avec `main`, résoudre tout conflit sur la branche et valider le widget et les notifications sur un appareil Android. Préserver la permission explicite et le réglage privé par défaut.
4. Continuer les cours quotidiens seulement avec droits d’usage vérifiés. Le convertisseur lit déjà des fichiers privés autorisés sans stockage public ; il ne constitue pas un flux temps réel. Préférer un import CSV intégré à Android avant d’ajouter des fournisseurs non validés.

Une session suivante peut repartir des commits et des résultats de CI. Ce fichier ne lance aucun agent, ne change aucun horaire et ne nécessite ni abonnement supplémentaire ni service payant.

## État après intégration du 14 décembre 2026

Les PR 2 (notifications et OHLC), 3 (clôtures TWSE), 4 (résumé portefeuille)
et 5 (collecte de contrôle) sont fusionnées. Le [build Android de main
49288144081](https://github.com/Zanymonkey/Orion/actions/runs/49288144081)
correspond au commit `a9f09a2` et réunit ces fonctions. La collecte TWSE
automatisée ne publie pas les prix ; l’archivage durable reste privé.

Reprendre ensuite la validation physique et l’intégration des cours
autorisés avec le moteur, sans confondre prix affichés, données ajustées
pour le backtest et observations locales. Les APK CI utilisent une
signature de débogage qui peut varier entre builds. Une signature de
distribution stable exige un stockage privé approuvé de la clé ; ne pas
mettre de clé dans le dépôt. Les versions natives iPhone, Mac et Windows
restent distinctes de la PWA actuelle.

## 14 décembre — reprise après PR 13 et 14

Les PR [13](https://github.com/Zanymonkey/Orion/pull/13) et [14](https://github.com/Zanymonkey/Orion/pull/14) sont fusionnées. Le [build 49322098723](https://github.com/Zanymonkey/Orion/actions/runs/49322098723), commit `d2132f4581ca5bfc2e1a563d6ede2f20bf34d069`, a réussi la compilation, la vérification de signature et les tests instrumentés API 35 (notification locale, widget, association et continuité de mise à jour compatible). Le [ZIP de débogage](https://github.com/Zanymonkey/Orion/actions/runs/49322098723/artifacts/16771911627) expire le 21 décembre 2026 à 15:29 UTC. La clôture de secours reste en lecture seule. La collecte automatique de positions et le téléphone physique restent à valider.

Lot candidat distinct : état effectif des notifications (consentement, permission Android, canal et planification), suppression de l’avis actif à la désactivation, contrôles instrumentés supplémentaires. 27 contrôles Java de politique réussis localement, CI Android du candidat à vérifier avant fusion. Aucun horaire ni permission supplémentaire, aucune donnée tierce. Étape suivante : contrôler cette CI, puis poursuivre la surveillance locale sur une source dont identité, devise, base de prix et fraîcheur sont confirmées. Ne pas modifier la branche historique ni dupliquer les chantiers en cours.

## 14 décembre — reprise après PR 17

La PR 2 est fusionnée, sa CI 49280575312 est verte et main contient ses
commits. PR 15, 16 et 17 intégrées ; le [build main 49334734625](https://github.com/Zanymonkey/Orion/actions/runs/49334734625)
du commit `ca5d6338f048a39cd96b5da9a48c33753638fa38` a réussi l'installation,
le widget et la mise à jour compatible sur API 35, et le test Android 8
API 26. [APK de test](https://github.com/Zanymonkey/Orion/actions/runs/49334734625/artifacts/16779028184)
(expiration 21 décembre 16:27 UTC). Aucun test sur téléphone physique.

Lot candidat : actualisation directe et explicite d'une clôture TWSE déjà
associée, avec vérification d'identité, date et snapshot avant écriture.
12 tests Java locaux réussis ; CI Android du nouveau lot à vérifier avant
intégration. Pas de nouveau fournisseur ni horaire. Ne pas confondre ce
parcours manuel avec une surveillance automatique ; poursuivre ensuite
l'opt-in de surveillance, le traitement des opérations sur titres et les
notifications privées. Runners Linux standard du dépôt public, rétention
existante, quotas du compte non accessibles.


## 16 décembre — intégrité du bulletin Android

Reprise sur main `3de18fdfd3c64d78bc0bb86b2fbc12667ec3b00c`. PR 23, 24, 80 et 81 confirmées fusionnées ; CI Android main [49774761472](https://github.com/Zanymonkey/Orion/actions/runs/49774761472) réussie. Aucune PR ouverte lors du contrôle. Six workflows et le cahier des charges d'exécution relus.

Un bulletin local de type inattendu est désormais indisponible plutôt que de faire planter l'écran. Pour une nouvelle actualisation, les dates valides des métadonnées et du bulletin conservé sont deux bornes indépendantes : aucune ne peut reculer, même si l'autre est corrompue. La date interne d'un bulletin précédemment conservé reste une borne après recul de l'horloge, sans rendre ce bulletin visible ni notifier. Une actualisation valide de date égale ou plus récente peut réparer les métadonnées ; un indicateur d'erreur de type inattendu est présenté comme échec sur l'écran des alertes. Le consentement, le curseur anti-rejeu et le repli du widget restent inchangés.

30 contrôles Java locaux sur la politique exacte (fixtures synthétiques) réussis ; comportement de recul avec métadonnées invalides reproduit avant correction au niveau de la politique. Tests instrumentés ajoutés pour les préférences Android réelles et l'écran. CI Android complète requise avant fusion ; aucun appareil physique ni nouvelle donnée réelle testés. Si les deux dates sont irrécupérables, une actualisation valide peut reconstruire le cache ; une date valide mais future peut nécessiter la vérification de l'horloge. Pas de protection contre une réécriture cohérente malveillante de toutes les préférences.

Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; 191 artefacts actifs, 23 639 043 octets, quota global inaccessible. Aucun achat, nouveau fournisseur, droit, dépendance, horaire ou rétention. Aucun déclenchement automatique de seuil TWSE. Prochaine reprise : vérifier CI exacte du candidat, puis données et parcours financiers autorisés et distribution durable. La signature permanente et l'essai physique restent distincts des tests sur émulateur ; ne pas désinstaller l'ancien APK sans sauvegarde vérifiée.

## 16 décembre — cohérence du bulletin dans le widget

Reprise sur main `7595e0a101c0befbfad315077ffdf53b2776fc05`, PR [91](https://github.com/Zanymonkey/Orion/pull/91) fusionnée après revue du SHA exact et succès de sa [CI Android](https://github.com/Zanymonkey/Orion/actions/runs/49866086777), API 26 et 35, signature jetable et mise à jour. [CI main 49877750371](https://github.com/Zanymonkey/Orion/actions/runs/49877750371) en cours au contrôle, sans relance. PR 23 et 24 déjà fusionnées, aucun autre PR ouvert au contrôle. Six workflows et exigences d'exécution relus.

Le volet Alertes et le résumé de l'accueil utilisent désormais le même bulletin validé que la liste d'alertes : date, nombre dédupliqué et dernier titre proviennent du contenu conservé, non de métadonnées indépendantes. Un bulletin absent, illisible ou futur ne présente plus un ancien titre orphelin. Une métadonnée de titre, compte ou date corrompue ne masque plus un bulletin valide. La fraîcheur de 48 heures reste affichée en première ligne et le statut d'échec de collecte reste conservé. Pas de modification des notifications, consentements, curseurs ni bornes anti-recul ; les anciens caches sans bulletin nécessitent une actualisation. La lecture JSON du cache borné peut coûter davantage qu'une lecture de métadonnées ; vérifier le rendu intégré sur émulateur et téléphone.

14 contrôles Java locaux sur le rendu pur réussis avec --release 17, fichiers de logique et de test comparés aux empreintes Git. Défaut identifié par revue de code, tests Android de corruption et cohérence ajoutés ; exécution instrumentée à vérifier par la CI exacte avant fusion. Pas de téléphone, de certificat permanent ni de nouvelle donnée réelle testés. Aucun fournisseur, droit de redistribution, permission, dépendance, horaire ni rétention ajouté ; un test supplémentaire dans le workflow existant. Dépôt public, runners standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; 207 artefacts actifs, 26 470 513 octets au relevé, quota global inaccessible. Suite : vérifier CI main et candidate, continuer parcours financiers intégrés et distribution Android durable. Les alertes automatiques TWSE brutes restent désactivées.

## 16 décembre — liaison recherche locale / clôture TWSE

PR [92](https://github.com/Zanymonkey/Orion/pull/92) fusionnée sur le SHA revu
`545d75fd59a79eb7d0c4821eb46b78ec54be662b` après [CI Android candidate réussie](https://github.com/Zanymonkey/Orion/actions/runs/49878344734) ;
[CI main précédente](https://github.com/Zanymonkey/Orion/actions/runs/49877750371) réussie. Les deux commits intermédiaires ne touchaient que les données publiques radar/alertes, sans conflit. Base de ce lot : `3afd6117d6ae9c6b7d0d2e5397267b55c136d662`. PR 23 et 24 déjà fusionnées, aucun autre PR ouvert au contrôle. Six workflows et exigences d'exécution relus.

La recherche locale propose maintenant la consultation officielle TWSE pour
les deux seules clés exactes déjà vérifiées en TWD, sans déduire une place
ou une devise d'un ticker. L'ouverture préremplit uniquement le code ; le
bouton de lecture reste une action explicite. Les collisions de registre
restent bloquantes, y compris si un filtre masque la seconde identité. Pas
de nouveau prix réel lu ni de changement des règles d'association : 2330
uniquement, manuelle ; 2317 descriptive. L'historique ajusté et le backtest
restent distincts des clôtures brutes. 14 contrôles Java locaux sur les fichiers
exactement testés (`ff0eb3a21c71c32df9fca4ad12888582fd435194`,
`5c9dad76376c8a0912844d3938ff6df409c1801a`) réussis avec JDK 17 ; tests
Android de navigation et de refus de collision ajoutés à la CI existante,
à valider avant fusion. Pas de test physique ni clé permanente.

Aucun achat, dépendance, permission, horaire, rétention, nouveau fournisseur
ou droit de redistribution présumé. Dépôt public, runners standard gratuits
selon https://docs.github.com/en/billing/concepts/product-billing/github-actions ;
les pages d'artefacts évoluaient pendant le relevé (environ 27 Mo), quota
agrégé du compte inaccessible. Git direct échoue (DNS), connecteur actif.
Suite : vérifier CI exacte du candidat, puis données et analyse intégrées,
distribution sous clé privée durable et validation physique ; aucune alerte
automatique TWSE sur clôtures brutes.

## 16 décembre — consultation TWSE hors connexion

PR [93](https://github.com/Zanymonkey/Orion/pull/93) fusionnée sur le SHA revu `e55d444ed43db58a89b64debf96485363d0ee6a7`, [CI candidate réussie](https://github.com/Zanymonkey/Orion/actions/runs/49891990722) (API 26/35, widget, continuité et répétition de signature). Base de ce lot `e7a3f170fb21f51c1e54dabd8d92c327874e2797`, [CI main en cours au relevé](https://github.com/Zanymonkey/Orion/actions/runs/49902408168). Aucun autre PR ouvert et six workflows examinés ; permissions inchangées.

Deux copies privées bornées des extraits 11549, une par code vérifié, consultation explicite sans réseau et affichage en repli distinct. Aucun cours conservé ne peut être associé à une position. L’ancienne réponse ne remplace pas la dernière séance ; futur, corruption, mauvais code, prix incohérents et empreinte invalide refusés. Même séance corrigée permise ; correction d’horloge ou effacement explicite si une copie future bloque une réponse ancienne. Une modification du code efface le résultat. Source primaire, licence, date de séance et empreinte d’origine conservées, sans CSV ni publication de données. Le secours 11548 reste descriptif. Une empreinte d’export n’est pas une signature de la copie locale.

23 contrôles Java locaux sur les fichiers exacts (moteur `ff0eb3a21c71c32df9fca4ad12888582fd435194`, politique `3adfedc99ba70aaed88cdd878359e92dcde7f7a1`, test `e7e599c954088d88fe6f44af1cdcfc2d67ca32ae`), compilation --release 17. Tests Android de stockage, repli, isolement, navigation, effacement et récupération ajoutés à la CI existante, à valider avant fusion. Pas de téléphone, de prix réel ni de certificat durable testé. Git direct échoue (DNS), connecteur actif. Dépôt public : runners standard gratuits selon https://docs.github.com/en/billing/concepts/product-billing/github-actions ; 211 artefacts actifs, 27 158 644 octets au relevé, quota global inaccessible. Catalogue https://data.gov.tw/en/datasets/11549 : accès gratuit, Open Government Data License v1.0. Aucun achat, abonnement, dépendance, permission, horaire ni rétention ajouté. Suite : vérifier les CI exactes, poursuivre intégration financière, distribution Android durable et essai physique. Alertes automatiques TWSE brutes toujours désactivées.

### 16 décembre — CI du cache TWSE, correction du test d'annulation

Main relu sur `1c3d5d0b7222241e04384c453a37433815690788` : seul un commit de données publiques sépare ce SHA de la base de la PR 94 ; PR 23 et 24 fusionnées. Six workflows examinés. La relance [main 49902408168](https://github.com/Zanymonkey/Orion/actions/runs/49902408168) a réussi. Le [candidat 49903060857](https://github.com/Zanymonkey/Orion/actions/runs/49903060857) a échoué sur API 26 dans checkSystemPickerCancellation : après Back, DocumentsUI reste au premier plan huit secondes. Ce n'est pas un échec attribué au cache TWSE ; la cause de la navigation du sélecteur reste à confirmer. Aucune autre CI active ni autre PR ouverte au relevé. Reprise sur la PR 94 non fusionnée, sans nouvelle branche concurrente et sans relancer le SHA en échec.

Le test autorise une seule action Back supplémentaire si le premier délai expire et que DocumentsUI reste au premier plan, en journalisant explicitement la récupération. Aucun Back supplémentaire vers ORION ou une application étrangère ; un second échec reste bloquant. Les assertions originales sur le retour, le résultat importé, l'association et le widget sont conservées. Aucun changement de production. 19 contrôles Java locaux sur six scénarios simulés (`bbe0ef58f47b461798d2ab051daf8cbb7f8c8b79`, `8bf3a0f4e71de6823bd8793120f5cc296ca07799`) réussis avec JDK 17 ; exécution Android intégrée non encore validée. La correction peut ajouter huit secondes au test en cas de récupération ; elle ne démontre pas l'origine du défaut.

211 artefacts actifs, 26 994 391 octets au relevé par pages ; quota global inaccessible. Runners publics standard gratuits selon https://docs.github.com/en/billing/concepts/product-billing/github-actions ; aucun achat, permission, dépendance, horaire, rétention, nouveau fournisseur ni nouvelle donnée tierce. Aucun appareil physique, certificat durable ou cours réel testé. Suite : vérifier la CI push exacte de la PR 94, revue du diff et absence de conflit avant fusion ; si le test échoue encore, analyser les diagnostics plutôt que multiplier les relances. Poursuivre les parcours financiers intégrés et la distribution Android durable. Les alertes automatiques TWSE brutes restent désactivées.


### 16 décembre — recherche directe dans le pilote TWSE

PR 94 fusionnée en `dc48f7f2bc0b747994046e95153819b8090223a5` après revue du SHA `090054204327f5783ba4c3ee7f74dcda899fa0b8` et [CI candidate 49914305493](https://github.com/Zanymonkey/Orion/actions/runs/49914305493) réussie, API 26/35, cache descriptif, widget, signature jetable et continuité. Main a avancé de deux commits de données publiques uniquement avant fusion ; aucun conflit. PR 23 et 24 fusionnées. Six workflows relus, 212 artefacts actifs / 27 158 634 octets ; quota de compte inaccessible. Aucun relancement de CI.

La recherche explicite et hors ligne dans les deux cotations TWSE déjà prises en charge facilite le parcours par nom sans registre externe : résultat distinct puis ouverture volontaire de la cotation, lecture en ligne ou cache. Aucune inférence d’ADR ni d’autre place ; aucun nouveau fournisseur, prix, droit, dépendance, horaire, rétention ou publication de données. 22 contrôles Java locaux sur les fichiers exacts (blobs `77f0e6a14988b0c76093b3ad55112f2d96676f7e` et `48b41610052d469cc87bf9108bfd29fce6164d0d`), compilation --release 17. Tests Android ajoutés à la CI existante ; compilation Android et parcours instrumentés encore à valider. Git direct DNS indisponible, connecteur fonctionnel. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage. Aucun téléphone physique, certificat durable, cours réel ni registre réel testé. Suite : vérifier les CI exactes de main et du candidat, puis poursuivre couverture autorisée, historique, positions et distribution. Pas d’alertes automatiques TWSE brutes.

### 17 décembre — de la recherche pilote à l’analyse locale

PR 95 fusionnée en `bf46fe429b016f1f4e9e4ab86791d34b01d11c17` après revue exacte de `cab7cab099a7bb41dc626541be0b7fdbfb4a314b`, [CI candidate 49926980907](https://github.com/Zanymonkey/Orion/actions/runs/49926980907) et [CI principale 49926706512](https://github.com/Zanymonkey/Orion/actions/runs/49926706512) réussies (API 26/35, widget, signature jetable, continuité). Main avait seulement avancé sur deux fichiers d’alertes. Aucun PR concurrent ouvert au contrôle. Six workflows relus : aucun changement de permissions, dépendances, rétention, source ou horaire. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; environ 28 Mo d’artefacts au relevé, quota global inaccessible.

Le résultat pilote relie désormais aussi l’import d’historique à l’identité et à la devise exacte, en gardant les importations libres et par registre inchangées. Aucun téléchargement ni historique généré à partir d’une seule clôture. 22 contrôles Java locaux sur les fichiers exacts (blobs `bd06c13fc6caa8cc974494aa8ecd7c6ffffebeda` et `ff5818188577d60a703ac5d5acc80eab7b805087`), compilation --release 17. Tests Android ajoutés à la CI existante pour le JSON synthétique, refus de devise JSON/CSV et retour au backtest synthétique. Leur exécution et la compilation Android restent à vérifier avant fusion. Aucun nouveau cours réel, téléphone physique ou certificat durable testé. Pas d’alerte automatique TWSE brute. Suite : vérifier la CI exacte du candidat, puis couvrir des historiques autorisés et la distribution Android durable. Git direct DNS indisponible ; connecteur fonctionnel.


### 17 décembre — cohérence du parcours clôture / historique

PR 96 fusionnée en `faf50b86bcf029e46608ef82a6b02954a2f8ca09` après revue exacte de `36c8dc02689e469cc97ff22b35b2a98c0825a5ed`, [CI candidate 49936919003](https://github.com/Zanymonkey/Orion/actions/runs/49936919003) et [CI principale antérieure 49936518098](https://github.com/Zanymonkey/Orion/actions/runs/49936518098) réussies sur API 26/35 (signature jetable, widget, continuité). Main avait seulement avancé sur deux fichiers d’alertes avant fusion. [CI main 49945971241](https://github.com/Zanymonkey/Orion/actions/runs/49945971241) en cours ; ne pas relancer. Aucun PR concurrent ouvert au contrôle. Six workflows examinés ; 216 artefacts actifs / 27 837 089 octets ; quota de compte inaccessible. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage.

La consultation de clôture ouvre désormais l’import séparé de l’historique pour le code actuellement saisi parmi les deux cotations pilotes. La devise requise est dérivée de la clé exacte sélectionnée, quel que soit le chemin (registre ou pilote). Le contrôle d’import est inchangé ; les autres clés et imports libres restent inchangés. 32 contrôles Java locaux sur les fichiers exacts (blobs `3d57228b796e4f878adf7c165a9556dfaf77403c` et `df7f3e8b0f4b9d4a4606d61ebb79de4517ef5914`), compilation --release 17. Tests instrumentés adaptés au registre et ajoutés pour le bouton selon le code. Pas de test local Android complet, pas de nouveau cours réel, téléphone physique ou certificat durable. Pas de changement de permission, licence, fournisseur, dépendance, horaire, rétention ou publication de données ; alertes automatiques TWSE brutes désactivées. Git direct DNS indisponible, connecteur fonctionnel. Suite : vérifier les CI exactes de main et du candidat avant fusion, puis poursuivre historiques autorisés, suivi des positions et distribution Android sous garde privée.


### 17 décembre — continuité des éditions réglementaires TWSE

PR 97 fusionnée sur le SHA revu `d51cf4f91cb87f6b79e8b14cea65539ce6e564eb`, après [CI candidate 49946219492](https://github.com/Zanymonkey/Orion/actions/runs/49946219492) réussie (API 26/35, widget, signature jetable et continuité) et CI main précédente 49945971241 réussie. Main avait seulement avancé sur trois fichiers de données publiques. Base de ce lot : `59a6ef06831b2f139a2c74c81664a4234967be10`. [CI Android main 49954240961](https://github.com/Zanymonkey/Orion/actions/runs/49954240961) en cours ; ne pas relancer. Aucun autre PR ouvert au contrôle. Six workflows relus.

La collecte 18415 conserve la dernière date d’édition civile canonique corroborée par la date de collecte en fuseau Taipei, y compris lors des pannes, et refuse le recul d’édition avant toute insertion. Même édition corrigée et nouvelle édition acceptées ; les autres flux continuent. L’ancienne logique perdait cette date au premier échec (régression reproduite localement). Dix tests Python ciblés réussis, deux nouveaux, sur les blobs `c815dbe7a7b2dee45ca6d6a3e3baa5b8d0f19312` et `3336df5f497d2c79b81e740eab8f59e211da4f97` avec le parseur réel `f19073e455ce0efff2c0f76ac890a1182b72a618`. CI Python complète requise avant fusion. Une date absente des anciens caches ne peut être reconstruite ; aucune garantie d’intégrité cryptographique ni de monotonie de l’horloge de collecte. Aucun nouvel export, cours réel ou fournisseur. La source Fed a répondu 404 au dernier radar ; l’annuaire officiel https://www.federalreserve.gov/feeds/feeds.htm existe toujours, mais le flux XML n’a pas pu être vérifié ici : ne pas substituer d’URL sans preuve. Aucun contournement SEC.

Dépôt public, runners standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; 218 artefacts actifs / 28 292 324 octets au relevé, quota global inaccessible. Aucun achat, dépendance, permission, nouvel horaire ou rétention. Git direct DNS indisponible ; connecteur actif. Pas de téléphone physique, certificat permanent ni alerte automatique TWSE brute. Suite : vérifier CI Python candidate et CI Android main, fusionner seulement le SHA revu sans conflit, poursuivre données financières autorisées, positions et distribution durable.


### 17 décembre — cohérence des devises pour l'import libre Android

PR 98 fusionnée en `06764b815e3bcb4f7ef6c5977b792795671a286d` après revue de `7e5bbb1842c3429730b658b15dd28aa7a5127199` et [CI Python candidate 49954592815](https://github.com/Zanymonkey/Orion/actions/runs/49954592815) réussie. [CI Android main 49954240961](https://github.com/Zanymonkey/Orion/actions/runs/49954240961), [CI Python main 49963019076](https://github.com/Zanymonkey/Orion/actions/runs/49963019076) et [Radar main 49963019144](https://github.com/Zanymonkey/Orion/actions/runs/49963019144) réussis. Une publication Pages a été annulée ; vérifier le déploiement plus récent avant toute relance. Base `e8036858b7d22fcaf7ced96c3ab19b4dfe763a27` (seul le cache public radar a avancé après fusion). Le dernier relevé du radar affiche Fed et ECB disponibles, TWSE 18415 et couverture TPEx 18418 au 17 décembre, GlobeNewswire HTTP 403 et SEC non configurée ; ne pas contourner ces refus. L'annuaire Fed pointe toujours vers press_all.xml, inaccessible depuis la recherche web, mais le dernier radar l'a collecté. Aucun changement de fournisseur.

L'import libre vérifie désormais la devise connue des deux cotations pilotes indépendamment de la sélection, avant les calculs et lors de l'association d'une clôture. Casse neutralisée uniquement pour la restriction, sans conversion ni assimilation aux ADR. 44 contrôles Java locaux (12 nouveaux) sur les blobs `e207bd1fa3e26d176e95494d725499ae4cb3ab24` et `c952c60d9d151d18525cd2bbae2d677e4e1738be`, JDK 17. Tests instrumentés ajoutés, CI Android complète requise avant fusion. Pas de nouveau prix réel, appareil physique ou certificat permanent testé. Les historiques libres de ces deux clés dans une devise différente sont refusés ; pas de changement des positions existantes, ni des autres cotations. Les alertes automatiques TWSE brutes restent désactivées.

Six workflows examinés ; dépôt public, runners standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; 219 artefacts actifs / 28 464 414 octets au relevé, quota global inaccessible. Aucun achat, dépendance, permission, licence, nouvel horaire, rétention ni publication de données. Git direct DNS indisponible, connecteur actif. Suite : vérifier CI exacte du candidat, puis poursuivre historiques autorisés, suivi des positions, APK signé sous garde privée et validation physique.


### 17 décembre — cohérence des devises des positions locales

PR 99 fusionnée en `2544663fa2dfaf9d40d547425da4ea8659961c2b` après revue de `372207bff2edcb2f4013f94972dc42ec712c3e59` et [CI candidate 49963340707](https://github.com/Zanymonkey/Orion/actions/runs/49963340707) réussie, API 26/35, lint, signature jetable et continuité. Main avait avancé sur deux fichiers d'alertes seulement. [CI main 49971802094](https://github.com/Zanymonkey/Orion/actions/runs/49971802094) en cours ; ne pas relancer. Aucun autre PR ouvert au relevé après fusion ; six workflows et exigences runtime relus.

Les positions héritées de devise incompatible pour XTAI:2330/2317 restent conservées sans P/L ni constat de seuil, y compris widget, sauvegarde/restauration inchangées ; création ou association incompatible refusée. Aucune conversion ni modification automatique des anciennes positions ; modification volontaire des champs existants toujours possible. Dix contrôles Java locaux sur les fichiers exacts (blobs attendus `638a64bee37d146af6483dd961dac72994d21641` et `9b9f0e78e0c275a8bb8dc5195ec49ac4872e3790`) avec JDK 21 --release 17. Test Android synthétique ajouté (stockage, P/L, widget, sauvegarde, TWD et ADR distinct) ; CI intégrée requise avant fusion. Pas de test physique, de certificat permanent ou de nouveau cours réel. Alertes automatiques TWSE brutes désactivées.

Runners standard publics gratuits selon https://docs.github.com/en/billing/concepts/product-billing/github-actions ; environ 28,8 Mo d'artefacts actifs au relevé (pagination évolutive), quota global inaccessible. Aucun achat, permission, dépendance, fournisseur, nouvel horaire, rétention ni publication de données. Git direct DNS indisponible, connecteur actif. Suite : vérifier CI exacte du candidat, puis données et analyse intégrées, suivi privé et distribution Android sous garde de clé privée ; pas de désinstallation sans sauvegarde vérifiée.


### 17 décembre — parcours recherche vers position sans cours

PR 100 fusionnée en `98462927b111ff60dcac333496e42eae3f8bf9bb` après revue de `c6b1d15d2d5e465e74b4127e74476139a56ef171` et [CI candidate 49971977384](https://github.com/Zanymonkey/Orion/actions/runs/49971977384) et [CI main précédente 49971802094](https://github.com/Zanymonkey/Orion/actions/runs/49971802094) réussies. Les étapes lint, build, signature jetable, widget, installation et continuité API 26/35 sont vertes. [CI main 49979198911](https://github.com/Zanymonkey/Orion/actions/runs/49979198911) en cours/attente au relevé ; ne pas relancer. Aucun autre PR ouvert au contrôle. Six workflows et exigences runtime relus.

La recherche pilote et le registre non ambigu donnent accès au formulaire de position sur les deux cotations TWD déjà vérifiées, sans cours ni écriture implicite. Les anciennes positions de même identité sont chargées, les montants restent explicites. Le refus des ADR et clés inconnues est inchangé. 17 contrôles Java locaux sur les blobs `638a64bee37d146af6483dd961dac72994d21641` et `2670de347a13e2cf7819058a795b47fe87f624d5` (7 nouveaux contrôles, --release 17). Le nouveau parcours UI et l'absence d'écriture ont des tests instrumentés à exécuter dans la CI ; pas de test Android local ni de nouveau prix réel. Aucun changement de couverture d'association officielle ou d'alerte automatique TWSE.

Runners standard publics gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; 223 artefacts actifs / 29 384 254 octets au relevé, quota global inaccessible. Aucun achat, permission, dépendance, fournisseur, nouvel horaire, rétention ni publication de données. Git direct DNS indisponible, connecteur actif. La signature de distribution reste sous garde privée, aucun certificat permanent ni téléphone physique disponible. Suite : vérifier CI exacte du candidat, puis historiques réels autorisés, suivi privé et distribution Android durable.


### 17 décembre — alignement du convertisseur privé et de la devise Android

PR 101 fusionnée en `265450354ba783458ec4491f554cfa5dc8e10ca4` après revue de `50b6fc6f3ed4ef4a0fc725bad646bfaf9f914bc0`, [CI candidate 49979403550](https://github.com/Zanymonkey/Orion/actions/runs/49979403550) et [CI précédente 49979198911](https://github.com/Zanymonkey/Orion/actions/runs/49979198911) vertes. Étapes lint, build, signature jetable, widget, installation et continuité API 26/35 réussies. [CI main 49987427724](https://github.com/Zanymonkey/Orion/actions/runs/49987427724) en cours ; ne pas relancer. Six workflows relus ; aucun autre PR ouvert au contrôle.

Le convertisseur Python hors ligne refuse maintenant les deux clés pilotes avec devise incompatible avant de produire un JSON inutilisable sur Android ; les ADR et autres clés restent distinctes. Pas de modification des règles Android, des bases de prix ou de l'identité déclarée. Quatre tests Python ciblés réussis (25 échecs avant correction), incluant refus de sortie standard et préservation de l'export privé. Blobs testés `2cdaa13be67720966f1c069cfb3ccb84ecf43938` et `f2c9b4770ec31951db3c186ad27770cfd9d5c06c`. CI Python complète requise avant fusion. Aucun nouveau cours réel, téléphone physique ou certificat permanent testé.

224 artefacts actifs / 29 332 624 octets au relevé par pages ; quota global inaccessible. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage. Aucun achat, permission, dépendance, fournisseur, nouvel horaire, rétention ni publication de données. Git direct DNS indisponible, connecteur actif. Le candidat de distribution code 4 reste gelé sur la fusion #100 et géré séparément ; aucune relance de signature ou reconstruction concurrente. Le code 3 retiré ne doit pas être proposé. Suite : vérifier les CI exactes, poursuivre les historiques autorisés et les parcours privés ; ne pas activer les alertes automatiques TWSE brutes.


### 17 décembre — archive privée Hon Hai, sélection indépendante

PR 102 fusionnée en `cff6990f6c45ba3020d104d2d6d80068726a952c` après revue de `f4dc2d26b2387bb73cf8fcad2e32e7383a10c5c1` et CI [Python 49987667336](https://github.com/Zanymonkey/Orion/actions/runs/49987667336), [Android 49987667308](https://github.com/Zanymonkey/Orion/actions/runs/49987667308) vertes. CI main précédente 49987427724 verte ; [Python main 49996101751](https://github.com/Zanymonkey/Orion/actions/runs/49996101751) verte, [Android main 49996101467](https://github.com/Zanymonkey/Orion/actions/runs/49996101467) en cours, ne pas relancer. Six workflows relus, aucun PR ouvert au contrôle.

La collecte et l’export hors ligne acceptent maintenant une sélection explicite 2317 sans modifier le format ni le mode par défaut 2330. Archives distinctes, 15 séances synthétiques par titre, pas de substitution ou d’étiquette ajustée. Cinq tests ciblés réussis après cinq erreurs sur la base avant modification ; blobs testés b8d877dda459e55ff0db4eed14b90ae64074c421, d00e295b0f17a088e5521d980cfb64af24739f9d et 1cf52b0d52c7db1780943922778b5fd29af8baa6. Dépendances locales existantes vérifiées 6df7b918cc4d80290409052821391d3536144afa et 2cdaa13be67720966f1c069cfb3ccb84ecf43938. Test HTTP simulé, aucun prix réel téléchargé ou publié, aucun téléphone physique ni certificat permanent. CI complète requise avant fusion ; tester ensuite l’import Hon Hai de bout en bout sur émulateur.

226 artefacts actifs / 29 628 335 octets, quota global inaccessible ; runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage. Licence et accès gratuit du jeu 11549 confirmés sur https://data.gov.tw/en/datasets/11549. Aucun achat, permission, dépendance, fournisseur, nouvel horaire, rétention ni publication de données. Git direct DNS indisponible, connecteur actif. Le candidat code 4 reste gelé sur la fusion #100 et géré séparément ; aucune relance de signature ou reconstruction concurrente. Le code 3 retiré ne doit pas être proposé. Suite : vérifier les CI exactes, poursuivre le parcours historique Android et les positions privées ; ne pas activer les alertes automatiques TWSE brutes.


### 17 décembre — test transversal Hon Hai sur Android (candidat)

PR 103 fusionnée en `0d792e70b8df0dceadc8eaf38e81935ba7ab2fa6` après revue de `d3cd627a8f26dd0cb2d5ccece7c506eb3ea2645a` ; [Python 49996578348](https://github.com/Zanymonkey/Orion/actions/runs/49996578348) et [Android 49996578434](https://github.com/Zanymonkey/Orion/actions/runs/49996578434) réussies. Six workflows relus, aucun PR ouvert après fusion. CI main Python 50004914000 et contrôle TWSE 50004914459 réussis ; Android 50004914117 et Pages 50004912772 en cours au contrôle, pas de relance.

La CI existante génère une seconde série synthétique via le véritable exporteur Python et vérifie sur Android la lecture du JSON Hon Hai, le refus du JSON TSMC à la place du titre sélectionné, puis la récupération de l'affichage descriptif. La sélection système réelle TSMC reste inchangée ; Hon Hai utilise le flux d'octets directement sur API 26 et 35, sans prétendre tester une seconde sélection système. Aucun code de production modifié. Générateur testé localement (30 archives synthétiques, dates, identités, prix distincts, lacune et refus d'un code non pris en charge ; blob 1fa161ac3c5a767bc9f5d818031dad07ead5337a). Exporteur et test instrumenté du candidat à vérifier en CI avant fusion. Pas de SDK ou téléphone physique testé ici, Git direct DNS indisponible. Aucun prix réel téléchargé ni publié dans ce chantier.

228 artefacts actifs / 29 929 659 octets au relevé ; quota global inaccessible. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; jeu 11549 gratuit et licence v1.0 selon https://data.gov.tw/en/datasets/11549. Aucun achat, permission, dépendance, fournisseur, nouvel horaire ou rétention. Candidat code 4 préservé sur fusion #100 ; aucune relance de signature ni dossier concurrent. Suite : vérifier CI exacte du candidat, puis étendre les historiques autorisés et les parcours privés ; aucune alerte automatique TWSE brute.


### 17 décembre — collecte groupée des deux pilotes (candidat)

PR 104 fusionnée en `de8819b0626c50bd00816866e66b8cc3bcfa4b31` après revue de `6838d37344a5e579256ca22ebf1ab266977ce410` et [CI Android 50005166230](https://github.com/Zanymonkey/Orion/actions/runs/50005166230) réussie (export synthétique Hon Hai, import et récupération, API 26/35, widget, continuité et clé jetable). [CI main précédente 50004914117](https://github.com/Zanymonkey/Orion/actions/runs/50004914117) réussie. Six workflows relus, aucun PR ouvert après fusion. Candidat code 4 préservé sur fusion #100, aucune signature ou reconstruction concurrente.

Le mode CLI privé facultatif --all-pilots réutilise une seule réponse officielle pour archiver séparément 2317 et 2330, avec refus explicite et code de sortie non nul en cas de résultat partiel. Mode individuel, formats et tâche hébergée existants inchangés. Tests synthétiques locaux : 10 contrôles existants + 5 nouveaux, 8 erreurs reproduites sur la base avant correction, 15 tests réussis après correction. Blobs testés collecteur cb7a40888c2639464e1693e097d586bf52b79de1, tests 4b10400ada6649ff83b92ae4bbbace6768afdbec, calendrier inchangé 6df7b918cc4d80290409052821391d3536144afa. CI de collecte exacte requise avant fusion ; pas de données réelles téléchargées ici, pas de test physique ni de certificat permanent. Pas de transaction globale ni de nouvelle tentative automatique.

230 artefacts actifs / 30 284 270 octets ; quota global inaccessible. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; jeu 11549 gratuit et licence v1.0 confirmés sur https://data.gov.tw/en/datasets/11549. Aucun achat, permission, dépendance, fournisseur, nouvel horaire ou rétention. Git direct DNS indisponible, connecteur actif. Suite : vérifier CI exacte du candidat, poursuivre les historiques autorisés et parcours financiers privés ; alertes automatiques TWSE brutes désactivées.


### 17 décembre — correction CI de la PR 105

Reprise sur main `ed02d604f801f400535936bd9e82be7149b22094` (seuls deux fichiers publics d’alertes ont changé depuis la base de la PR 105). Six workflows consultés. [CI Android main 50014710555](https://github.com/Zanymonkey/Orion/actions/runs/50014710555) réussie ; [CI TWSE 50015145832](https://github.com/Zanymonkey/Orion/actions/runs/50015145832) a échoué sur Python 3.12 : `--all-pilots --code 2330` a effectué une seconde collecte simulée au lieu d’être rejeté. Le contrôle réel a été sauté. Ne pas fusionner le SHA initial. Le défaut 2330 est désormais appliqué après le parsing ; les deux options explicites restent exclusives. Tests renforcés sur les deux ordres, deux codes, absence de requête et comportement individuel implicite/explicite. Huit contrôles locaux isolés du routage main avec entrées/sorties simulées sur Python 3.13 réussis ; Python 3.12 et suite complète du candidat à vérifier par la CI existante. Pas de relance du SHA en échec. Aucun nouveau fournisseur, droit, dépendance, horaire, rétention, prix réel publié ni modification du candidat Android code 4. Git direct DNS indisponible. Quota global inaccessible ; runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage, jeu TWSE 11549 gratuit et licence ouverte v1.0 selon https://data.gov.tw/en/datasets/11549. Suite : vérifier le nouveau SHA de PR 105 et sa CI TWSE avant fusion ; si verte poursuivre collecte et export privés, sans alerte automatique sur clôtures brutes.

### 17 décembre — contrôle réel groupé des deux pilotes (candidat)

Reprise sur main `b4091eef1106a15df3d02384667f26ba79a5d66b`, PR 23, 24 et 105 fermées et fusionnées ; aucun PR ouvert au contrôle. [CI TWSE de main 50025353583](https://github.com/Zanymonkey/Orion/actions/runs/50025353583) et [CI du correctif 50025270352](https://github.com/Zanymonkey/Orion/actions/runs/50025270352) réussies. [Pages 50026530107](https://github.com/Zanymonkey/Orion/actions/runs/50026530107) réussie. Six workflows et exigences runtime relus. Candidat Android code 4 gelé sur fusion #100 ; pas de reconstruction, signature, relance ni test physique.

La tâche TWSE existante utilise maintenant --all-pilots en lieu et place du contrôle individuel : une seule requête, même planification, permission, timeout et runner. Pas d'artefact ni de prix dans le rapport. Nouveau test synthétique des trois issues CLI et liste exhaustive des champs publics, exécuté localement sur Python 3.13.5 avec les blobs de production inchangés ad43fbb5673f50dd60091848d07ebae9bd07098c et 6df7b918cc4d80290409052821391d3536144afa (un test, trois sous-cas réussis). Les dépendances et la CI complète sont à vérifier sur le SHA candidat. Pas de nouveau prix réel téléchargé localement. Un résultat partiel est désormais un échec du job mais ne supprime pas le résultat valide du second pilote. Les anciens journaux individuels restent tels quels. Pas de stockage durable ni de signal automatique TWSE brut.

231 artefacts actifs / 30 634 098 octets au relevé, quota global inaccessible ; runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage. Licence et accès gratuit du jeu 11549 confirmés sur https://data.gov.tw/en/datasets/11549 ; aucun achat, dépendance, fournisseur, permission ou horaire supplémentaire. Git direct DNS indisponible, connecteur actif. Suite : vérifier CI exacte du candidat, y compris les deux résultats officiels, ne pas relancer si en cours ; poursuivre ensuite les historiques autorisés et leur intégration privée. Ne pas activer les alertes automatiques TWSE brutes.


### 17 décembre — bornes d'autorisation et cohérence de la date TWSE (candidat)

Reprise sur main `de380dddfaa071d69e3ce82ed83c979cbbf9f5f0`, PR 106 fusionnée,
[CI TWSE main 50037525254](https://github.com/Zanymonkey/Orion/actions/runs/50037525254)
et [Pages 50037526110](https://github.com/Zanymonkey/Orion/actions/runs/50037526110) réussies.
Aucun PR ouvert au contrôle ; six workflows et exigences runtime relus.
Collecte et export partagent la borne prudente du 23 mai 2017 et le jour de
Taipei. Refus avant écriture pour les dates hors couverture ou malformées ;
les fichiers existants ne sont pas effacés. Tests synthétiques ajoutés, CI
exacte requise avant fusion. Git direct DNS indisponible, connecteur actif.
231 artefacts recensés / 30 748 359 octets non expirés au relevé ; quota global
inaccessible. Runners publics standard gratuits selon
https://docs.github.com/en/actions/concepts/billing-and-usage ; jeu 11549
gratuit, licence v1.0, précision de portée dans https://data.gov.tw/dataset/11549.
Pas de nouvel achat, horaire, permission, dépendance, fournisseur ou rétention.
Candidat code 4 gelé sur fusion #100, aucune reconstruction ni signature
concurrente, aucun téléphone physique ni certificat permanent testé.
Suite : vérifier toutes les CI du SHA candidat avant fusion, puis poursuivre
les parcours privés et les historiques autorisés sans alerte TWSE brute.


### 17 décembre — intégrité de séance Android 11549 (candidat)

PR [107](https://github.com/Zanymonkey/Orion/pull/107) fusionnée sur le SHA revu
après succès des CI [Android](https://github.com/Zanymonkey/Orion/actions/runs/50046379294),
[Python](https://github.com/Zanymonkey/Orion/actions/runs/50046379363) et
[TWSE](https://github.com/Zanymonkey/Orion/actions/runs/50046379467).
Base de ce lot : `78699d15a082de3b05dada8724bf8c9301f094af`. Aucun PR ouvert au contrôle après fusion ; six workflows et exigences runtime relus. CI main déjà lancées, sans relance.

La lecture Android du jeu 11549 vérifie la date et l'identité de toutes les lignes avant d'accepter un titre sélectionné : pas de mélange de séances, de code dupliqué ou de date hors couverture (23 mai 2017). Le cache masque aussi les copies antérieures sans les effacer ; le prochain téléchargement valide peut les remplacer. Tests Java synthétiques des deux pilotes, des lignes non sélectionnées et du cache ajoutés à la CI existante. Pas de modification du secours 11548, des positions stockées, des alertes automatiques ni de la signature de distribution. Git direct DNS indisponible ; tests locaux complets non revendiqués, CI du SHA candidat requise avant fusion.

232 artefacts actifs / 31 280 085 octets au relevé ; quota global inaccessible. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; jeu 11549 gratuit, licence v1.0, portée précisée sur https://data.gov.tw/dataset/11549. Aucun achat, nouvel horaire, fournisseur, permission ou dépendance. Candidat code 4 gelé sur fusion #100 ; aucun dossier concurrent ni relance de signature, aucun téléphone physique ni certificat permanent testé. Suite : vérifier CI main et candidate, continuer les historiques autorisés et parcours financiers privés sans alerte TWSE brute.


### 17 décembre — contrôle du contrat d’archive TWSE sur Android (candidat)

PR [108](https://github.com/Zanymonkey/Orion/pull/108) fusionnée sur SHA revu `28055c0f4dc1488886fc2190c6fe5f03b959a9f4` après succès de la [CI Android](https://github.com/Zanymonkey/Orion/actions/runs/50058257865), y compris API 26/35, widget, signature jetable et mise à jour. La divergence de main avant fusion ne concernait que deux JSON d’alertes. Reprise depuis `589e44fbae476c01f89022c3d431694efaccb5d3`, aucun PR ouvert, six workflows et exigences runtime relus.

L’import JSON reconnaît la source exacte émise par l’exporteur privé 11549 et contrôle identité, TWD, statut non ajusté, absence de déclaration price_basis, borne de date et présence/format des empreintes et marqueurs de comparaison de chaque séance. L’écran explicite que ces contrôles ne prouvent ni l’origine ni l’exactitude. Un fichier altéré ne peut pas devenir un historique ajusté ou une clôture associable sous ce contrat. Les autres sources déclarées restent inchangées. Tests instrumentés sur les deux fichiers générés par Python, sept mutations par titre ; CI exacte requise. Git direct DNS indisponible, aucun test local complet revendiqué.

234 artefacts actifs / 31 292 203 octets au relevé ; quota global inaccessible. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; jeu 11549 gratuit et licence v1.0 selon https://data.gov.tw/en/datasets/11549. Aucun achat, permission, dépendance, horaire ni fournisseur ajouté. Candidat code 4 gelé sur fusion #100 ; aucun dossier concurrent ni relance de signature, aucun téléphone physique ni certificat permanent testé. Suite : vérifier CI exacte et poursuivre les historiques autorisés et parcours financiers privés sans activer d’alerte automatique TWSE brute.


### 17 décembre — historique Android local glissant (candidat)

PR [109](https://github.com/Zanymonkey/Orion/pull/109) fusionnée sur SHA revu `34c5400c2001a65259e533b7f44d0380e8eaccd5` après succès de la [CI Android](https://github.com/Zanymonkey/Orion/actions/runs/50069553287), API 26/35, widget, signature jetable et mise à jour. La divergence de main ne concernait que deux JSON d’alertes. Reprise depuis `20965f34bf09fc25f63e9599ef8c1f66ab4e0331`, aucun PR ouvert, six workflows et exigences runtime relus.

Le flux primaire TWSE réussi alimente le tampon privé de 250 séances par code ; le bouton d’analyse de la cotation sélectionnée relit le contrat JSON descriptif existant hors réseau. Tests de déduplication, conflits, ordre, séparation, limite, effacement et parcours UI synthétique des deux titres ; CI Android exacte requise. Aucun historique réel préexistant supposé, aucun comblement ni récupération du cache antérieur. Git direct DNS indisponible ; pas de test local complet revendiqué. Aucun achat, nouvel horaire, source, permission ou dépendance ; runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage, quota global inaccessible ; licence TWSE vérifiée sur https://data.gov.tw/en/datasets/11549. Candidat code 4 gelé sur fusion #100 ; aucun dossier concurrent ni relance de signature, aucun téléphone physique ou certificat permanent testé. Suite : vérifier CI exacte du candidat, corriger si nécessaire, continuer vers collecte locale durable autorisée et parcours financiers privés sans activer d’alerte automatique TWSE brute.


### 17 décembre — état de disponibilité de l’historique local Android

Reprise sur main après fusion #110 `e51a1177ccc61eab9daac7a4231845e9fae0b55b`. [CI exacte 50083129376](https://github.com/Zanymonkey/Orion/actions/runs/50083129376) réussie, API 26/35, test d’analyse des deux historiques locaux, widget, signature jetable et continuité. [CI main 50093763573](https://github.com/Zanymonkey/Orion/actions/runs/50093763573) à contrôler sans relance. Aucun autre PR ouvert au relevé après fusion ; six workflows et exigences runtime relus. Candidat : état local explicite (compteur, dates, seuil 15, défaut distinct du vide) et blocage de l’analyse locale prématurée, sans modifier les imports externes. Revérification avant import, au retour et après import. Tests synthétiques Java et Android ajoutés ; validation CI exacte avant fusion. Git direct DNS indisponible, pas de test Android local revendiqué.

239 artefacts actifs / 32 454 951 octets relevés ; quota global inaccessible. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; jeu 11549 gratuit et licence v1.0 selon https://data.gov.tw/en/datasets/11549. Aucun achat, permission, dépendance, horaire ni fournisseur ajouté. Distribution code 4 gelée sur fusion #100 ; aucun dossier concurrent ni relance de signature, aucun téléphone physique ni certificat permanent testé. Les alertes automatiques TWSE brutes restent désactivées. Suite : vérifier CI exacte du nouveau candidat puis poursuivre l’interopérabilité des historiques privés et les parcours financiers locaux.


### 19 décembre — résilience du shell PWA (candidat)

Reprise main `6aef62c4ba1f6bbd917a592b4ee5949b25858af4`, #162 déjà fusionnée : CI exacte 50514494055 et CI main 50516076276 réussies, Pages 50516075025 réussie. Aucun PR ouvert au relevé REST. Six workflows inspectés. Candidat : cache shell v30, requêtes GET limitées aux ressources du shell et aux navigations racine/index du périmètre ; réponse locale en cas de panne réseau ou HTTP 5xx, jamais pour 401/403/404/429 lors d'une réponse réseau ; scripts versionnés installés servis depuis leur cache exact. Activation ne supprime que les anciens caches shell numériques, conserve le radar et les autres caches non concernés. Aucun cache de marché ajouté, aucune position publiée. Quatre nouveaux tests synthétiques du service worker (quatre échecs avant correction, quatre réussites après sous Node 22 avec VM simulée) ; suite Node/Python complète via CI exacte avant fusion. Pas de navigateur réel. Une navigation en ligne peut recevoir une nouvelle page avant activation du nouveau worker ; les scripts de version inconnue restent au réseau, pas de garantie de chargement pendant un déploiement interrompu. Git direct DNS indisponible. Radar planifié 50497692583 : 4/5 sources, SEC 40, TPEX 65 ; GlobeNewswire 403, retry_after 2026-12-19T21:53:54Z respecté. TWSE indépendant 50313797202 réussi. 286 artefacts actifs / 44 211 459 octets ; quota global inaccessible. Licence https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, nouvelle permission, dépendance, horaire ni fournisseur. Candidat Android code 5 et dossier de distribution inchangés ; signature durable et essai physique distincts. Aucune alerte automatique TWSE brute. Suite : vérifier CI exacte et déploiement, puis poursuivre parcours financiers et collecte autorisée. V1 non livrée.


### 19 décembre — conserver l’observation publique de panne totale (candidat)

PR #163 fusionnée sur `bd3f0eac43285d7da054c3c6d678dade96fb3ad1` après revue de `70b1a85acdaff0641f698c5887f7b73b08d5ef90`, [CI candidate 50520431104](https://github.com/Zanymonkey/Orion/actions/runs/50520431104) réussie ; divergence limitée à data/radar.json. [CI main 50525977175](https://github.com/Zanymonkey/Orion/actions/runs/50525977175) et [Pages 50525976173](https://github.com/Zanymonkey/Orion/actions/runs/50525976173) réussies. Aucun PR ouvert après fusion, six workflows inspectés. Candidat : stocker séparément une observation minimale du dernier contrôle en échec total dans le cache public existant, sans articles ni données privées et sans requête vers la clé synthétique. Un succès strictement plus récent rend l’observation obsolète ; un contrôle plus ancien ne l'efface pas. Fonctionnement best effort si cache bloqué/évincé ; pas de garantie multi-onglet sans Web Locks. Quatre régressions reproduites et six scénarios isolés réussis dans un moteur JS avec stockage/réseau/validation simulés ; deux nouveaux tests Node avec validation réelle du bulletin ajoutés. Syntaxe candidate vérifiée ; CI complète exacte requise, pas de navigateur réel. Cache shell v31. Radar planifié [50524421897](https://github.com/Zanymonkey/Orion/actions/runs/50524421897) réussi à 18:35 UTC (4/5 sources, SEC 40, TPEX 65), délai GlobeNewswire 21:53:54 UTC respecté ; contrôle TWSE indépendant [50313797202](https://github.com/Zanymonkey/Orion/actions/runs/50313797202) réussi le 18 décembre. 286 artefacts actifs / 44 255 307 octets recensés (quota global inaccessible). Licence https://data.gov.tw/en/datasets/11549 et gratuité des runners standard publics https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, fournisseur ou donnée privée ajoutée. Git direct DNS indisponible. Android code 5 et dossier de distribution préservés, aucune signature durable ni appareil physique testé ; aucune alerte automatique TWSE brute. Suite : vérifier CI exacte et Pages, reprendre le parcours natif et la distribution unique ; contrôler la prochaine collecte après retry_after. V1 non livrée.


### 19 décembre — navigation du widget Alertes Android (candidat)

Reprise main `64088c980a8716bccd962df35e24ca1f347d6b2d`, PR #164 fusionnée après revue du SHA `75ce8fd8e03b544e6527d88b21fdae2959405439`, [CI 50526114725](https://github.com/Zanymonkey/Orion/actions/runs/50526114725) et [CI main 50532062079](https://github.com/Zanymonkey/Orion/actions/runs/50532062079) réussies. Aucun PR ouvert après fusion, six workflows inspectés. Candidat Android : toucher le corps du volet Alertes ouvre directement le bulletin natif déjà disponible hors ligne, plutôt que l'accueil ; autres destinations inchangées. Intent explicite, sans données, extras ou autorisation supplémentaire ; PendingIntent immuable conservé. Test instrumenté de résolution des sept destinations et de présence du gestionnaire de clic sur les RemoteViews existantes ; CI Android exacte API 26/35 obligatoire. Pas de test physique ni de clic launcher revendiqué. Aucun changement de consentement, de flux, de fréquence, de signature ou de notification. Radar planifié [50524421897](https://github.com/Zanymonkey/Orion/actions/runs/50524421897) : 4/5 sources, SEC 40, GlobeNewswire 403 avec délai jusqu'au 19 décembre 21:53:54 UTC respecté ; TWSE indépendant [50313797202](https://github.com/Zanymonkey/Orion/actions/runs/50313797202) réussi. Licence https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage vérifiées ; quota global inaccessible. Aucun achat, nouveau fournisseur, horaire, dépendance, permission ou donnée privée. Le code 5 préparé et son dossier privé restent distincts de ce candidat ; aucune signature durable, aucun appareil physique ni alerte automatique TWSE brute. Suite : vérifier CI exacte et main, compléter le clic réel si possible, contrôler la reprise GlobeNewswire après échéance. V1 non livrée.

### 19 décembre — isolation des étapes de rafraîchissement Android (candidat)

PR #165 fusionnée sur `efdaac6b173afda7a29c9fad6416f68ca26bc048` après revue de `21e98878b05a2c1575ed24b3d23cca91706ff4a8` et [CI exacte 50532178290](https://github.com/Zanymonkey/Orion/actions/runs/50532178290) réussie, y compris API 26/35, signature jetable et mise à jour. [CI main 50538282192](https://github.com/Zanymonkey/Orion/actions/runs/50538282192) en cours au relevé, pas de relance. Aucun PR ouvert après fusion, six workflows inspectés. Candidat : une exception d'exécution résiduelle dans une étape publique (notamment lors de l'écriture du diagnostic d'échec) ne bloque plus les suivantes ; arrêt des étapes restantes si génération annulée, et tentative de clôture du job même si le rendu du widget échoue. Diagnostic local fixe par numéro d'étape, sans contenu ni exception brute ; pas de garantie de persistance si stockage indisponible. Huit contrôles synthétiques Java 17 exécutés localement sur la logique isolée, intégrés à la CI Android existante ; pas de SDK, appareil physique ni test réel du service local. Radar planifié [50524421897](https://github.com/Zanymonkey/Orion/actions/runs/50524421897) : 4/5 sources, SEC 40, délai GlobeNewswire 21:53:54 UTC respecté ; TWSE indépendant [50313797202](https://github.com/Zanymonkey/Orion/actions/runs/50313797202) réussi. 287 artefacts actifs / 44 471 706 octets recensés ; quota global inaccessible. Licence https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, nouveau fournisseur ni donnée privée. Code 5 et circuit unique préservés, aucune signature durable ni alerte automatique TWSE brute. Git direct DNS indisponible. Suite : CI exacte et main, contrôler prochaine relève après échéance GlobeNewswire, poursuivre la qualification native et distribution unique. V1 non livrée.
