# ORION — Moteur de stratégie
Exigence utilisateur : proposer des actifs à étudier, des zones d'achat, stop loss et plusieurs take profits argumentés, actualisés et visibles dans l'application et le widget. Aucun ordre automatique.

## Données et garde-fous
Cours horodatés, devise, marché, OHLCV ajustés selon méthode documentée, fondamentaux datés, sources et catalyseurs. Refuser de produire des niveaux si données insuffisantes, périmées ou incohérentes. Ne pas inventer de prix, probabilités ou scores. Distinguer prix observé, estimation et scénario. Afficher liquidité, spread, frais, gaps et risque de perte. Stop non garanti.

## Méthodes
Supports/résistances sans données futures, ATR Wilder, moyennes mobiles, RSI, MACD, régression et R²; valorisation fondamentale par scénarios lorsque données disponibles. Entrée sous forme de zone, invalidation fondamentale et technique, stop adapté à volatilité et structure, TP1/TP2/TP3 fondés sur résistances ou valorisation, ratio rendement/risque par cible. Scénarios baissier, central, haussier sans probabilités inventées. Taille de position selon capital et budget de risque saisis localement. Pas de publication des positions privées.

## Validation
Tests unitaires sur séries connues, données manquantes, splits, dates, devises, absence de fuite temporelle. Backtests hors échantillon avec frais et glissement; afficher limites et taille d'échantillon. Journal des versions, sources et motifs de révision. Ne pas présenter un calcul manuel comme une recommandation automatique.

## Interface
Fiche actif : cours et date, zone d'achat, stop, TP1/2/3, ratios, horizon, thèse, invalidation, risques, sources et fraîcheur. Widget : résumé des niveaux validés, date et accès à la fiche. Si données indisponibles afficher explicitement aucun niveau calculable. Actualiser sur événement matériel ou données nouvelles, conserver historique.

Statut : spécification, pas encore implémentée ni testée. Priorité après passerelle d'alertes et widget Android initial; poursuivre sans dépenses supplémentaires.


### 19 décembre 2026 — simulation manuelle PWA (candidat)

Reprise sur main `4bc72702a289f7a1a58db081014a5af33f43e089` après fusion #158 (CI push 50490274507 réussie ; CI main 50495648074 et Pages 50495646814 en attente au relevé). Six workflows relus. La simulation acheteuse manuelle exige les cinq champs explicites, refuse les valeurs hors plage, calcule la quantité entière maximale par arithmétique décimale exacte sous les deux plafonds (capital et risque brut), et tronque seulement le ratio à quatre décimales. Toutes les valeurs doivent être dans une même devise ; aucun frais, gap, glissement, conseil, ordre ou cours ajouté. Trois défauts de l'ancien calcul reproduits (stop vide, sous-allocation décimale, quantité non sûre). Suite portefeuille exécutée sur le module candidat dans un moteur JS : Private portfolio: 120 checks passed. Syntaxe app.js et sw.js vérifiée. Cache PWA v26 ; CI exacte requise, aucun navigateur réel testé. Aucun achat, permission, dépendance, fournisseur ou horaire supplémentaire. Quota global inaccessible ; licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Android code 5 et dossier privé inchangés ; codes 3/4 exclus ; aucune alerte automatique TWSE brute. Suite : vérifier CI exacte et déploiement, puis reprendre parcours financiers et qualification Android dans le circuit unique. V1 Android non livrée.
