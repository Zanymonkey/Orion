# Vérifier une analyse Android

Dans l’écran d’analyse, le bouton **Vérifier cette analyse** ouvre une
explication facultative, repliée après chaque import. Aucun onglet
supplémentaire, aucun accès au réseau, et rien de plus dans le widget.
Le bouton disparaît dès qu'une autre lecture démarre ; une lecture
annulée, refusée ou interrompue ne lègue pas une explication à un autre
fichier.

Le panneau distingue un historique non déclaré ajusté, une clôture
future ou trop ancienne, et les critères techniques non satisfaits.
Pour un candidat récent, il montre le support, la résistance, l’ATR et
les nombres du plan calculé par le moteur Java. Le filtre de fraîcheur,
les prix affichés, les règles de stratégie, de backtest et de portefeuille
ne changent pas. Une ancienne série ajustée peut toujours servir à un
backtest historique.

Le SHA-256 est l’empreinte des octets lus. Il n’atteste ni la source ni
l’ajustement des cours. Aucune prédiction supplémentaire, aucun ordre
et aucune validation de provenance ne sont ajoutés.

Contrôles prévus dans la CI existante : parité avec Python, raisons et
formules sur fixtures synthétiques, audit replié à l’ouverture,
effacement lors d’une lecture abandonnée et reprise après interruption.

## 16 décembre — sécurité numérique de l'analyse et du backtest

Reprise depuis main `55a53bcdec7c264850b15a1aebaf04b635d70326`. PR 69 intégrée après revue du SHA exact et succès de la [CI 49705630745](https://github.com/Zanymonkey/Orion/actions/runs/49705630745) (API 26 et 35, publication de l'APK debug). CI main précédente 49705342386 verte. Aucun autre PR ouvert lors du contrôle.

Des OHLC positifs et finis ne garantissent pas des calculs finis. Les moteurs Java et Python refusent désormais explicitement les débordements de moyennes mobiles et du lissage de Wilder, ainsi que des résultats non finis du dimensionnement, du backtest et du benchmark. Le moteur Java conserve NaN pour une moyenne indisponible faute de séances, et l'écran d'analyse traite déjà IllegalArgumentException comme un refus. Le moteur Python refuse aussi un capital non fini. Les formules usuelles et les filtres de fraîcheur et de provenance restent inchangés. Cette protection est un contrôle des calculs, pas une validation des prix, de la précision flottante ou de toutes les valeurs extrêmes ; les deux moteurs ne sont pas déclarés strictement équivalents hors de leur plage numérique usuelle. Aucun ordre ni nouvelle alerte.

Six scénarios Java et cinq tests Python synthétiques exécutés localement ; le défaut Java et cinq échecs Python reproduits avec les versions précédentes. Les nouveaux tests sont intégrés aux workflows existants. La parité usuelle et les tests Android complets restent à confirmer en CI avant fusion. Aucun essai physique, certificat permanent ou cours réel nouveau. Les six workflows ont été lus ; aucun nouvel horaire, droit, permission, dépendance, fournisseur ou rétention. Les runners publics standard restent gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; 171 artefacts actifs, 20 677 883 octets, quota global inaccessible. Suite : vérifier les deux CI sur le SHA candidat, puis poursuivre les parcours d'analyse et de suivi intégrés, la collecte autorisée et la distribution Android durable. Aucun automatisme de position sur clôtures TWSE brutes.


## 16 décembre — fidélité de l'affichage des niveaux calculés

Reprise sur main `175755878d76d13f707bacadef424ae5b715173f`, PR 82 et 83 fusionnées, aucune PR ouverte au contrôle. [CI Android de la PR 82](https://github.com/Zanymonkey/Orion/actions/runs/49779721220) et [CI Android de main](https://github.com/Zanymonkey/Orion/actions/runs/49784857475) réussies, API 26/35 et publication contrôlée ; la PR 83 ne modifie que la spécification.

L'écran et l'audit partagent désormais un format décimal qui préserve la valeur flottante calculée, sans arrondi à six chiffres significatifs susceptible de rendre deux niveaux différents identiques à l'écran. Virgule décimale, notation scientifique si nécessaire ; valeurs non finies toujours indisponibles. L'affichage peut être plus long et ne certifie ni la précision économique des cours, ni le pas de cotation, ni la validité d'un ordre. Aucun calcul, seuil, consentement, source ou stockage modifié.

17 contrôles locaux réussis sur le formatteur Java exact, compilé avec un substitut de signatures du moteur (pas de calcul financier testé dans ce contrôle local). Collision des deux valeurs proches reproduite sur l'ancienne version. Suite ajoutée à la CI existante ; compilation avec le moteur réel, tests instrumentés et contrôle de la lisibilité physique à confirmer. Six workflows relus. Dépôt public, runners standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; 193 artefacts actifs, 24 009 940 octets, quota global inaccessible. Aucun nouvel horaire, achat, dépendance, permission, fournisseur ou rétention ; aucune donnée tierce ajoutée. Aucune activation automatique de seuil TWSE.

Prochaine reprise : vérifier CI Android sur SHA exact avant fusion, puis poursuite de l'intégration financière et de la distribution Android durable. Aucun appareil physique ni clé permanente ni nouvelle donnée réelle testés ; ne pas désinstaller un ancien APK debug sans export chiffré vérifié.


## 26 décembre — rendre le plan technique vérifiable et lisible (candidat main)

Reprise main `ac0ec913f2e58799a5ed474323525de15c4cb921` après fusion #239 ; CI push exacte [52014219878](https://github.com/Zanymonkey/Orion/actions/runs/52014219878) réussie (lint, compilation, tests API 26/35, widget, signature jetable et continuité). Divergence de main limitée au bulletin public avant fusion ; aucun conflit selon l’API GitHub. [CI main 52020630841](https://github.com/Zanymonkey/Orion/actions/runs/52020630841) en cours, non relancée. Six workflows et exigences runtime relus ; aucune PR ouverte après fusion.

Le résultat d'analyse distingue l’objectif théorique à 2R de la résistance observée (ce ne sont pas deux objectifs). L’écran et son audit partagent la distance brute au stop par unité et en pourcentage de l’entrée, hors frais et écarts d’exécution ; ce n’est ni une taille de position ni une perte maximale garantie. Le minimum du support et de (entrée − 2 × ATR) est écrit sans ambiguïté. Les conditions de fraîcheur et de provenance, le moteur, le backtest, les positions et le widget ne changent pas. Six contrôles Java locaux sur le seul formateur et des signatures substituées réussis ; huit assertions ajoutées au contrôle existant avec le moteur réel, CI Android push exacte requise. Aucun test physique ni compilation Android locale (Gradle/ADB absents, Git direct DNS indisponible).

Radar planifié [52014847230](https://github.com/Zanymonkey/Orion/actions/runs/52014847230) réussi : bulletin 26/12 22:00:04 UTC, 500 titres, 4/5 sources, SEC 40, TWSE 18415 valide (0 entrée), GlobeNewswire toujours limité jusqu’au 27/12 15:00:19 UTC, délai respecté. TWSE indépendant [51804263497](https://github.com/Zanymonkey/Orion/actions/runs/51804263497) réussi le 25/12 ; cadence irrégulière. 164 artefacts actifs / 44 676 085 octets sur deux pages ; quota global inaccessible. Dépôt public et droit push vérifiés ; gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licences https://data.gov.tw/en/datasets/11549, https://data.gov.tw/en/datasets/18415, https://data.gov.tw/en/datasets/18418 revérifiées. Aucun achat, permission, dépendance, horaire, rétention ni source ajouté.

Candidat distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intact ; [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie, releases vides. Aucun poste privé approuvé accessible ni preuve nouvelle de signature durable/essai physique. Signature locale sous garde du propriétaire puis essai physique nécessaires ; jamais de transmission de clé ou mot de passe, pas de nouveau dossier ni réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du candidat et main, poursuivre intégration financière et distribution séparément. V1 non livrée.


## 27 décembre — frontière JSON des historiques privés (candidat main)

Reprise sur main `2b63ba202b797e9adf71fef31c8d8bfd91677ccc`, PR #247 fusionnée après revue du SHA `76f92ed0d536952a4fb882417d9b78d29795bc12` et [CI push 52071675633](https://github.com/Zanymonkey/Orion/actions/runs/52071675633) réussie (lint, API 26/35, widget, signature jetable et continuité). [CI main précédente 52071521593](https://github.com/Zanymonkey/Orion/actions/runs/52071521593) réussie ; [CI main après fusion 52077811501](https://github.com/Zanymonkey/Orion/actions/runs/52077811501) en cours au relevé, non relancée. Six workflows et exigences runtime relus ; aucune PR ouverte après fusion.

Les fichiers OHLC JSON privés utilisent désormais le même contrôle structurel strict que les flux publics, après lecture bornée à 5 Mo et décodage UTF-8 strict. Refus des clés dupliquées (même alias Unicode), contenu après la racine, syntaxe non standard et profondeur supérieure à 32 avant les calculs, l'association de position ou le widget. Les contrôles de provenance, base de prix, dates, valeurs OHLC, SHA-256 des octets originaux et format CSV restent inchangés. Huit cas négatifs et un cas positif de structure ajoutés au test instrumenté d'import existant ; pas de test Android local ni physique revendiqué, CI exacte requise. La validation structurelle ajoute une passe de lecture et ne certifie pas l'exactitude des données ni des déclarations de source. Les fichiers historiques non conformes devront être réexportés en JSON standard.

Radar relevé à 2026-12-27T05:59:58.125652+00:00 : 500 titres, 4/5 sources, SEC 40, TPEx 4 codes ; GlobeNewswire 403 en pause jusqu'au 27/12 15:00:19 UTC, délai respecté. [Radar planifié 52038997034](https://github.com/Zanymonkey/Orion/actions/runs/52038997034) (27/12) et [TWSE indépendant 51804263497](https://github.com/Zanymonkey/Orion/actions/runs/51804263497) (25/12) réussis. Cadence irrégulière. Dépôt public et droit push vérifiés ; gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licences https://data.gov.tw/en/datasets/11549, https://data.gov.tw/en/datasets/18415, https://data.gov.tw/en/datasets/18418 revérifiées ; quota global inaccessible. Aucun achat, horaire, rétention, permission, dépendance, fournisseur ou donnée tierce ajouté.

Distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intacte, [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie (étapes revérifiées), releases publiques vides. Aucun accès démontré au poste privé approuvé ni preuve de signature durable ; signature locale sous garde du propriétaire puis essai physique restent indispensables, sans transmettre de clé ou mot de passe, sans nouveau circuit ni réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier les CI exactes puis poursuivre le parcours financier local et le chantier distribution séparément. V1 non livrée.


## 27 décembre — restauration des sauvegardes privées (candidat main)

PR #248 fusionnée sur `d6caf54bfd84461ea5ed767505c5f2c0a740b242` après revue du SHA `086942a494853320718aaad2434bc215a7ed4313`, [CI push 52077920339](https://github.com/Zanymonkey/Orion/actions/runs/52077920339) réussie, étapes API 26/35, lint, widget, signature jetable et mise à jour vérifiées. [CI main précédente 52077811501](https://github.com/Zanymonkey/Orion/actions/runs/52077811501) réussie ; [CI main 52083896791](https://github.com/Zanymonkey/Orion/actions/runs/52083896791) en cours au relevé, non relancée. Évolutions depuis la base limitées aux bulletins publics. Six workflows consultés, exigences runtime relues.

La restauration privée applique après authentification/déchiffrement le décodage UTF-8 strict et la frontière JSON commune avant toute confirmation ou écriture de position. Refus des champs dupliqués, alias Unicode, contenu terminal, profondeur excessive et encodage invalide. Ne modifie pas le format chiffré, les paramètres cryptographiques, la limite de taille, les contrôles métier ni la règle de non-écrasement. Tests instrumentés synthétiques (huit refus, acceptation des espaces ordinaires et restauration chiffrée existante via la même méthode) ; CI Android exacte requise, aucun test physique ni compilation Android locale revendiqués. Le contrôle structurel ne prouve pas la véracité financière du contenu authentifié.

Radar observé le 27/12 à 08:01 UTC : 500 titres, 4/5 sources opérationnelles, SEC 40, TPEx 4 codes, GlobeNewswire 403 et délai jusqu’à 15:00:19 UTC respecté. Derniers runs planifiés listés séparément : [Radar 52038997034](https://github.com/Zanymonkey/Orion/actions/runs/52038997034) et [TWSE 51804263497](https://github.com/Zanymonkey/Orion/actions/runs/51804263497), réussis ; cadence irrégulière. Dépôt public et droit push vérifiés, runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage, licences TWSE/TPEx https://data.gov.tw/en/datasets/11549 et https://data.gov.tw/en/datasets/18418 revérifiées ; quota global inaccessible. Aucun achat, permission, dépendance, horaire, rétention, fournisseur ou donnée tierce ajouté.

Distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intacte, [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie, aucune release publique. Signature durable sur poste privé approuvé et test physique non démontrés ; jamais de transmission de clé ou mot de passe, pas de nouveau circuit ni réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du candidat et main, poursuivre les tests de restauration et les parcours financiers locaux, distribution séparée. V1 non livrée.


## 27 décembre — vérification de l'écriture des sauvegardes (candidat main)

PR #249 fusionnée sur `aafdd3c02edc6e66856e0b9c77a7add2ed02e8eb` après revue de `1176dd17d83435d0d61b55f402c90f2f829834cb`, [CI push 52084016342](https://github.com/Zanymonkey/Orion/actions/runs/52084016342) et [CI main précédente 52083896791](https://github.com/Zanymonkey/Orion/actions/runs/52083896791) réussies (étapes API 26/35, lint, widget, signature jetable et mise à jour). API PR brute mergeable=true, état clean, divergence limitée à data/radar.json. [CI main 52090931533](https://github.com/Zanymonkey/Orion/actions/runs/52090931533) en attente au relevé, non relancée. Six workflows consultés, exigences runtime relues, aucune autre PR ouverte après fusion.

Après fermeture réussie du fichier exporté, relire la même URI choisie explicitement et comparer les octets chiffrés. L'écran distingue relecture identique (pas un test de restauration) et écriture non confirmée ; pas de suppression ni de modification des positions, pas de réessai implicite. Lecture bornée à 256 Kio comme auparavant ; refus des flux sans progression, compte invalide ou interruption. Un fournisseur de documents peut refuser la relecture ou bloquer malgré l'interruption ; la comparaison n'est pas une garantie de persistance ultérieure. 19 contrôles Java locaux sur les fichiers crypto et test, cible Java 17, dont 11 nouveaux. CI Android complète requise ; pas de test du fournisseur de documents réel ni de téléphone physique. Git direct DNS indisponible, Gradle/ADB absents localement.

Radar planifié [52084479781](https://github.com/Zanymonkey/Orion/actions/runs/52084479781) réussi ; bulletin du 27/12 à 08:56 UTC, 500 titres, 4/5 sources, SEC 40, TPEx 4 codes ; GlobeNewswire 403 et délai jusqu'au 27/12 15:00:19 UTC respecté. Contrôle TWSE indépendant [51804263497](https://github.com/Zanymonkey/Orion/actions/runs/51804263497) réussi le 25/12 ; cadence irrégulière. Dépôt public et permissions push vérifiés, gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licences https://data.gov.tw/en/datasets/11549 et https://data.gov.tw/en/datasets/18418 revérifiées ; quota global inaccessible. Aucun achat, horaire, rétention, permission, dépendance, fournisseur ou donnée tierce ajouté.

Distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intacte, [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie, releases publiques vides. Signature durable sur poste privé approuvé et essai physique restent distincts et non démontrés ; jamais de transmission de clé ou mot de passe, pas de nouveau circuit ni réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du candidat, puis poursuivre validation du parcours privé et données autorisées ; distribution séparée. V1 non livrée.


## 27 décembre — vérification sans restauration (candidat main)

PR #250 fusionnée sur `ad44f43f4489c8de73ca6182faf55107d993f592` après revue de `7ff2c5ef30b99b811fc1b4add9f8e1ad4911fcfc`, CI push [52091060556](https://github.com/Zanymonkey/Orion/actions/runs/52091060556) et CI main précédente [52090931533](https://github.com/Zanymonkey/Orion/actions/runs/52090931533) réussies ; étapes de compilation, lint, widget, API 26/35, signature jetable et mise à jour vérifiées. API PR brute mergeable=true, état clean, divergence limitée aux deux fichiers publics d'alertes. [CI main 52097610572](https://github.com/Zanymonkey/Orion/actions/runs/52097610572) en cours au relevé, non relancée. Six workflows consultés, aucun autre PR ouvert après fusion.

Ajout d'une action explicite de vérification d'une sauvegarde chiffrée existante sans restauration ; même authentification, décodage strict et limites que la restauration. Affiche uniquement le nombre de positions validées, aucun appel de restauration, aucun changement local. Tests instrumentés ajoutés pour la validation sans mutation, le refus d'une copie altérée et la présence des deux actions distinctes. CI complète requise, aucun test Android local ni physique revendiqué ; la disponibilité future du fichier et une restauration réelle restent distinctes. Aucun achat, dépendance, permission, source, horaire ni nouvelle rétention.

Radar planifié [52084479781](https://github.com/Zanymonkey/Orion/actions/runs/52084479781) réussi ; bulletin du 27/12 à 08:56 UTC, 500 titres, 4/5 sources, SEC 40, TPEx 4 codes ; GlobeNewswire 403 et délai jusqu'au 27/12 15:00:19 UTC respecté. Contrôle TWSE indépendant [51804263497](https://github.com/Zanymonkey/Orion/actions/runs/51804263497) réussi le 25/12 ; cadence irrégulière. Dépôt public et permissions push vérifiés, gratuité des runners standard publics selon https://docs.github.com/en/actions/concepts/billing-and-usage ; quota global inaccessible. Aucune nouvelle donnée tierce publiée ni licence présumée.

Distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intacte, [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie, releases publiques vides. Signature durable sur poste privé approuvé et essai physique restent distincts et non démontrés ; jamais de transmission de clé ou mot de passe, pas de nouveau circuit ni réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du candidat, puis poursuivre les parcours financiers locaux et la disponibilité des sources ; distribution séparée. V1 non livrée.
