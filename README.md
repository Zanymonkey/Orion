# Orion
ORION — Intelligence économique et financière prédictive

## V1 — socle expérimental
PWA sans dépendance, stockage local, saisie structurée en français des transactions, journal, import/export JSON, saisie manuelle des signaux et sources, calcul de taille de position et régression linéaire.
## Installation
Dans Settings > Pages, choisir Deploy from a branch, main, / (root). Ouvrir https://zanymonkey.github.io/Orion/ après publication. Compatibilité et installation à tester sur chaque appareil.
## Android natif — prototype
[Compilation APK](https://github.com/Zanymonkey/Orion/actions/workflows/android.yml) et [instructions par plateforme](docs/android-validation.md). Le prototype comprend le widget système à volets, le radar public, les taux de référence BCE, la recherche Wikidata par nom, l’analyse OHLC et le backtest locaux, ainsi que le suivi de positions à partir de clôtures importées. La CI construit un APK de débogage et vérifie l’installation et les écrans sur émulateur API 35. L’installation physique reste à valider.
## Sécurité
Dépôt public. Ne jamais y déposer de portefeuille, identifiants, clés API ou exports privés. Stockage local et exports non chiffrés dans ce prototype. Aucun ordre automatique.
## Feuille de route
- Radar mondial automatisé et dédoublonnage, sources primaires, intelligence industrielle et géopolitique.
- Audit reproductible, contre-analyse, risque, corrélations, backtesting.
- Stratégies argumentées, suivi des positions, TP/SL, alertes avec fraîcheur des cours.
- Assistant conversationnel avancé (modèle local à étudier), dictée, imports CSV/PDF, connecteurs financiers en lecture seule.
- Synchronisation privée chiffrée, notifications et widgets natifs selon faisabilité gratuite.
- Tests automatisés, validation navigateur et appareils.
## Limites
Pas de flux temps réel, de connexion bancaire, de LLM, de push, de widget natif, de transfert automatique des alertes ChatGPT ou de valorisation du portefeuille dans ce socle. Le parseur reconnaît un format limité et suppose la date du jour. Les stops ne garantissent pas la perte maximale. Aucun conseil financier professionnel. Aucun service payant obligatoire.

## Cours quotidiens : import privé
[Convertir un CSV OHLC autorisé](docs/market-data-import.md) en fichier lisible par l’analyse Android. Conversion hors ligne, sans compte ni source de cotations automatique.
