# Risque du backtest Android

Le rapport d’analyse OHLC ajustée affiche désormais la volatilité (écart-type
échantillonnal des rendements de l’équité simulée), le risque baissier
(racine de la moyenne des carrés des rendements négatifs, zéros inclus),
Sharpe et Sortino. Le taux sans risque est supposé nul. Ces valeurs sont
par observation importée, non annualisées : aucune hypothèse de 252 ou 365 séances
par an n'est imposée. L'équité comprend le capital initial et les évaluations
de fin d’observation, frais existants inclus. Le rapport donne le nombre de
rendements mesurés après les 60 observations d’amorçage ; 62 lignes
valides ne fournissent que deux rendements et ne prouvent pas que le
calendrier du marché est complet. Aucun ordre ni nouvelle stratégie.

Le budget de dimensionnement brut de 1 % mesure la distance entre l’entrée
et le stop avant frais et écarts de cours. Ce n’est pas une perte maximale :
le scénario partagé Java/Python à 10 000, entrée à 104 et stop à 99,
perd 100 hors frais et 104,06 après les frais simulés de 0,1 % par côté.
Un saut de cours au-delà du stop peut amplifier la perte.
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
