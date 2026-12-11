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
