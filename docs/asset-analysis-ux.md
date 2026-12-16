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
