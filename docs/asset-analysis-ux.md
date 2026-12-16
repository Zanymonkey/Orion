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
