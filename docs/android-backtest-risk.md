# Risque du backtest Android

Le rapport d’analyse OHLC ajustée affiche désormais la volatilité (écart-type
échantillonnal des rendements de l’équité simulée), le risque baissier
(racine de la moyenne des carrés des rendements négatifs, zéros inclus),
Sharpe et Sortino. Le taux sans risque est supposé nul. Ces valeurs sont
par observation, non annualisées : aucune hypothèse de 252 ou 365 séances
par an n'est imposée. L'équité comprend le capital initial et les évaluations
de fin de séance, frais existants inclus. Aucun ordre ni nouvelle stratégie.
Un ratio au dénominateur nul est indisponible, jamais remplacé par zéro.
Une équité invalide ne produit pas de mesure de risque. Un court échantillon
ne permet pas de conclure à une rentabilité future.

14 décembre 2026 : neuf scénarios synthétiques Java vérifiés localement.
La CI candidate vérifie la parité avec Python (facteur d'annualisation 1),
la compilation APK et l'affichage du rapport sur émulateur. Cette CI
reste à vérifier avant fusion. Aucun test sur téléphone, aucune donnée
tierce, nouvelle permission, requête réseau ou dépense.

Reprise : vérifier le commit de la PR et les tests API 26/35, puis les
contrôles sur main ; poursuivre la couverture des opérations sur titres
avant surveillance automatique TWSE. La garde de comparaison TWSE est
inchangée. Les branches Android existantes restent intactes.
