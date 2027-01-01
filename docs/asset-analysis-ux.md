# Analyse unifiée des actifs
Deux entrées: bouton Analyser sur chaque signal Radar/widget, ou recherche libre par nom, ticker, ISIN (actions, ETF, obligations, matières premières). Résoudre l'identité et demander une sélection uniquement en cas d'ambiguïté. Ne pas demander à l'utilisateur les données financières ou niveaux techniques disponibles automatiquement.

Fiche unique à volets: Synthèse, Fondamentaux adaptés à la classe d'actif, Graphique, Stratégie (entrée, SL, TP multiples, ratios, horizon), Risques et Sources/Audit. Afficher données horodatées, provenance, méthode, scénarios, invalidation et limites. Pas de score ou prix inventé; si données insuffisantes, expliquer et ne pas calculer les niveaux. Actions: surveiller, actualiser, enregistrer un achat confirmé, ouvrir la source. Un achat active le suivi selon docs/portfolio-monitoring.md. Respecter confidentialité et gratuité. Aucun ordre automatique.

Tests: recherche ambiguë, actif inconnu, classes d'actifs différentes, données périmées, ouverture directe depuis signal, absence de données, navigation mobile. Statut: spécification uniquement; résolution des actifs, collecte des cours et moteur d'analyse à implémenter.
## Vérifier un titre depuis une alerte Android

Une alerte du bulletin qui contient un symbole affiche **Vérifier cette
valeur**. Le bouton ouvre la recherche d’actifs et préremplit le symbole.
Si le bulletin indique une place, elle est affichée comme repère, sans
filtrer ni choisir la cotation : un même symbole peut désigner des titres
ou places différents. L’utilisateur confirme le titre, la place et la
devise avant d’analyser un historique.

Ni l’ouverture du bulletin, ni le bouton de l’alerte, ni la touche de
recherche du clavier sans registre local ne contactent Wikidata. Choisir
explicitement le bouton Wikidata pour une recherche en ligne, ou importer
un registre autorisé et sélectionner la recherche hors ligne. Cette
navigation n’ajoute aucune position, ne fournit pas de cours et ne
déclenche aucune notification. Les alertes macro sans symbole restent
lisibles sans bouton. Un bulletin en cache peut conserver jusqu’à trois
repères compatibles par alerte ; les anciens caches restent lisibles.

## Consulter les sources d’une alerte Android

Sous une alerte, **Sources de l’alerte** ouvre un volet replié par défaut.
Il liste jusqu’à trois premières adresses HTTPS distinctes compatibles,
dans l’ordre du bulletin, avec leur domaine réel. Les adresses incomplètes
ou non prises en charge sont ignorées ; l’alerte reste lisible. Un ancien
cache sans liens reste lisible aussi. L’appui sur un lien ouvre l’application
externe compatible avec ce lien ; afficher le volet ne contacte aucun site.
Les liens sont ceux fournis par le bulletin, pas des articles dont
l’application aurait vérifié la fiabilité, l’accès ou l’absence de redirection.
Aucun nouveau fournisseur, suivi de clic ni changement des notifications.

## 16 décembre — recherche locale vers une clôture officielle TWSE

Pour une identité non ambiguë du registre local portant exactement la clé
`XTAI:2330` ou `XTAI:2317`, le bouton **Consulter la clôture officielle**
ouvre la consultation native TWSE et préremplit le code. L'utilisateur
vérifie l'identité et la devise TWD, puis choisit **Lire la dernière séance
publiée**. Le registre est une déclaration, pas une preuve de cotation.
Aucun appel réseau n'est déclenché par la recherche ou l'ouverture de cette
page. Les autres places, les codes non vérifiés, les collisions même masquées
par un filtre et les résultats Wikidata non résolus ne proposent pas cette
route. L'analyse OHLC importée reste disponible séparément. La clôture brute
est descriptive ; 2330 reste le seul pilote d'association manuelle et 2317
reste en consultation seule. Aucun signal automatique, aucune extension de
couverture, de fournisseur, de licence ou de redistribution.


## 20 décembre — choix explicite de la recherche en ligne (candidat)

Le clavier Android exécutait une recherche Wikidata sans registre sur l'écran ordinaire, contrairement au parcours issu d'une alerte. Désormais, sur les deux parcours, la touche Recherche exécute uniquement la recherche dans un registre local déjà chargé ; en son absence elle indique les trois choix disponibles. Le bouton Wikidata reste le choix explicite qui transmet le terme, la recherche TWSE à trois cotations reste hors ligne et ne choisit pas de cours. Le libellé de confidentialité précise ce comportement. Aucun changement de fournisseur, d'identification, de devise ou de position.

Reprise main `70f2b2e26fc34c08e65170f7a9aee575c44819ef`, fusion #180 après [CI Android exacte 50628230236](https://github.com/Zanymonkey/Orion/actions/runs/50628230236) réussie et [CI main précédente 50628136567](https://github.com/Zanymonkey/Orion/actions/runs/50628136567) réussie (API 26/35, widget, signature jetable, continuité et préparation non signée). Divergence limitée au bulletin public. [CI main 50634339018](https://github.com/Zanymonkey/Orion/actions/runs/50634339018) en attente au relevé, pas de relance. Aucun autre PR ouvert au relevé. Nouveau test instrumenté du clavier ordinaire, test du parcours alerte conservé ; CI exacte requise, pas de test Android local ni physique revendiqué.

Radar planifié [50631161931](https://github.com/Zanymonkey/Orion/actions/runs/50631161931) réussi à 13:27 UTC : 180 titres, quatre sources sur cinq, SEC 40, TWSE 18415 accessible sans entrée, TPEX six identités ; délai GlobeNewswire jusqu'au 20 décembre 21:59:45 UTC respecté. Cadence irrégulière ; contrôle TWSE indépendant [50313797202](https://github.com/Zanymonkey/Orion/actions/runs/50313797202) réussi le 18 décembre. Six workflows relus (configuration, déclencheurs, permissions), quota global inaccessible ; licence https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, nouveau fournisseur ni publication de donnée tierce. Candidat code 5 précédent préservé, [CI 50445634488](https://github.com/Zanymonkey/Orion/actions/runs/50445634488) réussie ; aucune nouvelle signature, aucune alerte automatique TWSE brute. Suite : vérifier CI exacte et main, poursuivre qualification via circuit privé unique puis parcours financiers. V1 non livrée.


## 20 décembre — invalidation des résultats à la modification du terme (candidat)

Les boutons de cotation, analyse et position du résultat précédent restaient affichés après une modification du terme, avant même la recherche suivante. Effacer les résultats dès toute modification du champ ; ne réafficher un résultat asynchrone que si le terme correspond encore, et pour le registre local si le registre sélectionné est toujours le même. Les boutons de recherche et les règles de consentement sont inchangés. Aucun changement de devise, identité, position, source ou requête.

Reprise main `54d435a40de93ea0b14b5f83cdb49e038294b3f1` après fusion #181 et [CI exacte 50634452887](https://github.com/Zanymonkey/Orion/actions/runs/50634452887) réussie (API 26/35, widget, signature jetable et continuité). [CI main précédente 50634339018](https://github.com/Zanymonkey/Orion/actions/runs/50634339018) réussie ; [CI main 50640110047](https://github.com/Zanymonkey/Orion/actions/runs/50640110047) en cours. Aucun autre PR ouvert au relevé. Les tests instrumentés vérifient la disparition des routes privées et TWSE avant une nouvelle recherche ; CI exacte requise, Gradle/ADB absents et Git direct DNS indisponible. Aucun test physique ni signature durable. Candidat code 5 précédent préservé, [CI 50445634488](https://github.com/Zanymonkey/Orion/actions/runs/50445634488) réussie. Le test ne simule pas de réponse réseau tardive.

Dernier Radar planifié [50631161931](https://github.com/Zanymonkey/Orion/actions/runs/50631161931) réussi à 13:27 UTC : 180 titres, quatre sources sur cinq, SEC 40, TWSE 18415 accessible sans entrée, TPEX six identités ; GlobeNewswire 403 délai jusqu'au 20 décembre 21:59 UTC respecté. Cadence irrégulière (écart 6 h 59 entre les deux derniers runs planifiés). Contrôle TWSE indépendant [50313797202](https://github.com/Zanymonkey/Orion/actions/runs/50313797202) réussi le 18 décembre. Six workflows relus, 310 artefacts actifs / 49 151 273 octets recensés (pagination non atomique), quota global inaccessible. Licence https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, nouveau fournisseur ni publication de donnée tierce. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte et main, poursuivre qualification dans le circuit privé unique et parcours financiers. V1 non livrée.


## 20 décembre — recherche clavier des cotations locales (candidat)

Sans registre chargé, la touche Recherche ouvrait uniquement une erreur, même pour les trois cotations exactes déjà reconnues hors ligne. Elle emprunte désormais le parcours TWSE existant pour ces correspondances strictes. Une recherche inconnue reste locale et affiche une erreur ; Wikidata nécessite toujours son bouton explicite. Le registre chargé conserve la priorité. Aucun nouveau titre, prix, consentement réseau ni droit d'association ; MediaTek reste descriptif. Tests instrumentés : TSMC et MediaTek par clavier, ADR inconnu refusé, bouton TWSE toujours testé. Dix contrôles Java locaux sur le résolveur inchangé (blob ddeffc88f45eb6757103547cf1f87ca9c8cbd9ea), pas sur l'activité Android ; CI exacte requise.

Reprise main `7e7c0044e6c7a7acbfc076563e8ac942485c6315`, fusion #182 après revue du SHA db4734c7764df77d39a1f38c2c37a705dc2403e1 et [CI exacte 50640264919](https://github.com/Zanymonkey/Orion/actions/runs/50640264919) réussie (API 26/35, widget, signature jetable et continuité). [CI main précédente 50640110047](https://github.com/Zanymonkey/Orion/actions/runs/50640110047) réussie ; [CI main 50646639855](https://github.com/Zanymonkey/Orion/actions/runs/50646639855) en cours, ne pas relancer. Divergence de main limitée aux bulletins. Aucun autre PR ouvert au relevé. Le test instrumenté de recréation de PositionsActivity existe déjà (RuntimeSmoke, consommation et annulation), pas de doublon.

Dernier Radar planifié [50631161931](https://github.com/Zanymonkey/Orion/actions/runs/50631161931) réussi à 13:27 UTC : 180 titres, quatre sources sur cinq, SEC 40, TWSE 18415 accessible sans entrée, délai GlobeNewswire jusqu'au 20 décembre 21:59 UTC respecté. Cadence irrégulière ; contrôle TWSE indépendant [50313797202](https://github.com/Zanymonkey/Orion/actions/runs/50313797202) réussi le 18 décembre. Six workflows relus, 313 artefacts actifs / 50 193 444 octets recensés (pagination non atomique), quota global inaccessible. Licence https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, nouveau fournisseur ni donnée tierce publiée. Git direct DNS indisponible ; Gradle et ADB absents. Candidat code 5 précédent préservé ; aucune nouvelle signature, aucune alerte automatique TWSE brute. Suite : vérifier CI exacte et main, poursuivre qualification via circuit privé unique et parcours financiers. V1 non livrée.


## 30 décembre — gain/risque du plan local (candidat)

Le rapport d’analyse Android et son audit exposent la distance théorique à l’objectif par unité et le rapport brut (objectif − entrée) / (entrée − stop), à partir des niveaux déjà calculés. Ce ratio n’est ni un rendement attendu ni une probabilité de réussite ; frais et écarts d’exécution exclus. Un objectif ou un rapport non représentable ne masque pas une distance au stop valide. Aucun changement de stratégie, de niveau, de filtre de fraîcheur, de source, de consentement ou d’alerte. Aucun ratio courant sur série non ajustée ou périmée. Contrôles synthétiques du moteur et du parcours CSV → rapport ajoutés ; sept assertions isolées Java 17 sur la méthode et le format réussies, suite Android intégrale non exécutée localement (Git DNS indisponible, Gradle/ADB absents). CI push exacte obligatoire avant fusion.

Reprise main `16a59bc7af0faf5d5ddec0decd6ff8445393d2c8`, #310 fusionnée après revue de `9420bea112f2083af581267c79d7a75c0e3a1a4b`, [CI candidate 52715884589](https://github.com/Zanymonkey/Orion/actions/runs/52715884589) verte, API 26/35, widget, signature jetable et mise à jour ; divergence limitée aux bulletins. [CI main 52725250627](https://github.com/Zanymonkey/Orion/actions/runs/52725250627) en cours au relevé, non relancée. Six workflows relus, aucun PR ouvert après fusion. Radar [52720856255](https://github.com/Zanymonkey/Orion/actions/runs/52720856255) planifié réussi le 30 décembre à 09:25 UTC : 500 titres, 4/5 sources, SEC 40, TWSE 18415 valide, TPEx 66 codes distincts, GlobeNewswire 403 et délai jusqu’à 20:49:45 UTC respecté. Contrôle TWSE indépendant [52557689753](https://github.com/Zanymonkey/Orion/actions/runs/52557689753) réussi le 29 décembre ; cadence irrégulière. Dépôt public et droits push confirmés, 194 artefacts recensés, quota global inaccessible ; licence https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, source ou donnée tierce ajouté.

Distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intacte, [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie. Aucune release GitHub ni nouvelle preuve accessible de signature durable ; poste privé approuvé sous garde du propriétaire ou signature locale requis, jamais transmission de clé ou mot de passe. Aucun circuit concurrent, pas de réinstallation, aucun essai physique. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du candidat, puis poursuivre les parcours financiers locaux et la distribution séparément. V1 non livrée.


## 30 décembre — marge observée avant résistance (candidat main)

Le ratio gain/risque de l'objectif théorique, construit à deux fois la distance au stop, n'est pas le ratio utilisé par le filtre de sélection. Le rapport CSV et l'audit distinguent maintenant la marge observée (résistance − entrée) et son ratio au risque brut, avec le seuil existant de 2. Aucune modification du moteur, des seuils, du calcul des positions ou des signaux. Les séries brutes ou périmées ne présentent toujours pas de candidat courant. Une marge invalide ou non représentable reste indisponible. Onze assertions Java 17 sur la méthode isolée ont réussi ; tests de la classe complète, de parité et instrumentés à exécuter dans la CI Android exacte avant fusion. Pas de SDK/Gradle/ADB local ; Git direct DNS indisponible.

Reprise main `8dc2b8baf1bcf6dff978723c49c41a0df2c537af` : #311 fusionnée, [CI push 52725580964](https://github.com/Zanymonkey/Orion/actions/runs/52725580964) réussie, étapes API 26/35, widget, signature jetable et mise à jour vérifiées ; [CI main 52739906855](https://github.com/Zanymonkey/Orion/actions/runs/52739906855) réussie. Six workflows relus, droits push confirmés, aucun PR ouvert au relevé. Dernier Radar planifié [52720856255](https://github.com/Zanymonkey/Orion/actions/runs/52720856255) réussi le 30 décembre à 09:25 UTC : 500 titres, 4/5 sources, SEC 40, TWSE 18415 valide, TPEx 66 codes distincts, GlobeNewswire 403 avec délai jusqu'à 20:49:45 UTC respecté. Contrôle TWSE indépendant [52557689753](https://github.com/Zanymonkey/Orion/actions/runs/52557689753) réussi le 29 décembre ; cadence irrégulière. 197 artefacts recensés, quota global inaccessible ; licence https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, source ou donnée tierce ajouté.

Distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intacte, [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie. Aucune release GitHub ni nouvelle preuve accessible de signature durable ; poste privé approuvé sous garde du propriétaire ou signature locale requis, jamais transmission de clé ou mot de passe. Aucun circuit concurrent, pas de réinstallation, aucun essai physique. Alertes automatiques TWSE brutes désactivées. Suite : vérifier la CI exacte du candidat avant fusion, puis poursuivre les parcours financiers locaux et la distribution séparément. V1 non livrée.


## 30 décembre — audit numérique des filtres refusés (candidat main)

Le rapport CSV et l'audit expliquent désormais les valeurs réellement comparées lorsque la tendance, la plage, le stop ou le ratio empêchent un candidat. Le moteur conserve une trace distincte du Plan, uniquement pour les refus tardifs ; la comparaison et son seuil restent identiques. Un ratio non évalué n'est pas affiché. Aucune valeur de décision courante pour les séries brutes, périmées ou futures. Aucun transfert vers une position ou le widget Stratégies pour un refus. Trois fixtures synthétiques (ratio faible, clôture hors plage, stop négatif) vérifiées localement par calcul Java 17 isolé ; tests de la classe complète et du parcours CSV instrumenté ajoutés, CI Android exacte requise. Pas de SDK/Gradle/ADB local ; Git direct DNS indisponible. Aucun test physique.

#312 fusionnée sur `c18de2e0cf08e3679807319d8bc13c63330a693a` après revue de `64e95358c553da4b8d3ec8b0a31ff2f78f95f73c`, [CI push 52744263955](https://github.com/Zanymonkey/Orion/actions/runs/52744263955) verte, étapes API 26/35, widget, signature jetable et mise à jour vérifiées. Divergence de main limitée aux trois bulletins publics. [CI main 52753935117](https://github.com/Zanymonkey/Orion/actions/runs/52753935117) en cours au relevé, non relancée. Six workflows relus, droits push confirmés, aucun PR ouvert après fusion. Radar public à 12:01 UTC : 500 titres, 4/5 sources, SEC 40, TWSE 18415 valide (0 entrée), TPEx 66 codes distincts, GlobeNewswire 403 avec délai jusqu'à 20:49:45 UTC respecté. Derniers runs planifiés vérifiés séparément : [Radar 52720856255](https://github.com/Zanymonkey/Orion/actions/runs/52720856255) le 30 décembre, [TWSE 52557689753](https://github.com/Zanymonkey/Orion/actions/runs/52557689753) le 29 décembre ; cadence irrégulière. 198 artefacts recensés, quota global inaccessible ; licence https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, rétention, source ou donnée tierce ajouté.

Distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intacte, [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie. Aucune release GitHub ni nouvelle preuve accessible de signature durable ; poste privé approuvé sous garde du propriétaire ou signature locale requis, jamais transmission de clé ou mot de passe. Aucun circuit concurrent, pas de réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du candidat avant fusion, puis poursuivre les parcours financiers locaux et la distribution séparément. V1 non livrée.


## 30 décembre — comparaison explicite du backtest (candidat main)

Le rapport local présente l'écart de rendement historique stratégie − achat-conservation en points de pourcentage. Il précise que le comparateur existant investit tout le capital (fractions admises) à la première ouverture simulée, valorise à la dernière clôture, avec les mêmes frais par côté ; la stratégie utilise des unités entières et peut conserver du cash. Ce n'est pas un indice de marché. Aucun changement de moteur, seuil, historique, signal, position ou widget. Huit contrôles Java 17 sur la méthode isolée réussis ; tests de la classe complète et du parcours CSV ajoutés, CI Android exacte requise. Pas de SDK/Gradle/ADB local ; Git direct DNS indisponible. Aucun test physique.

#313 fusionnée sur `a63ca9a394c6abbe4928994f8fee044d0fe11b6d` après revue de `36d501a5ffa9bee26ff4d097e8a964c7845ed67f` et [CI push 52764130670](https://github.com/Zanymonkey/Orion/actions/runs/52764130670) verte, étapes API 26/35, widget, signature jetable et continuité vérifiées. Divergence limitée aux bulletins publics, fusion clean. [CI main 52774785972](https://github.com/Zanymonkey/Orion/actions/runs/52774785972) en cours au relevé, non relancée. Six workflows relus, droits push confirmés, aucun PR ouvert au relevé. Radar 30 décembre 12:01 UTC : 500 titres, 4/5 sources, SEC 40, TWSE 18415 valide (0 entrée), TPEx 66 codes distincts, GlobeNewswire 403 et délai jusqu'à 20:49:45 UTC respecté. Derniers runs planifiés distincts [Radar 52720856255](https://github.com/Zanymonkey/Orion/actions/runs/52720856255) le 30 décembre et [TWSE 52557689753](https://github.com/Zanymonkey/Orion/actions/runs/52557689753) le 29 décembre, verts ; cadence irrégulière. 200 artefacts recensés, quota global inaccessible ; licence https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, rétention, source ou donnée tierce ajouté.

Distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intacte, [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie, étapes vérifiées. Aucune release GitHub ni nouvelle preuve accessible de signature durable ; seul poste privé approuvé sous garde du propriétaire ou signature locale (jamais transmission de clé ou mot de passe). Pas de nouveau dossier, réinstallation ou essai physique. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du candidat avant fusion, puis poursuivre les parcours financiers locaux et la distribution séparément. V1 non livrée.
