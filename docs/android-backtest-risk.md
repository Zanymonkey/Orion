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

## 22 décembre 2026 — capital simulé et parité de la trajectoire (candidat)

Le rapport affiche la période effectivement simulée (première observation après
les 60 séances d’amorçage jusqu’à la dernière clôture importée) et le capital
final en devise du fichier, directement issu de la trajectoire d’équité. La
position ouverte éventuelle est valorisée à la dernière clôture, frais de sortie
simulés inclus ; ce capital n’est ni un solde bancaire ni le seul PnL des trades
clôturés. Aucun changement de stratégie, de seuil ou de données.

La comparaison Java/Python vérifie désormais chaque valeur d’équité (capital
initial compris) et le risque baissier par observation, avec un cas synthétique
long de 240 séances et un contrôle de l’affichage instrumenté. Aucun résultat de
ces nouveaux tests revendiqué avant la CI exacte. Git direct DNS indisponible,
Gradle et ADB absents localement.

Reprise main `3fb008e61bb24df4b35d7e9691a8f551943dca11` ; aucune PR ouverte au relevé, six workflows relus.
[CI main 51008496493](https://github.com/Zanymonkey/Orion/actions/runs/51008496493)
réussie au deuxième essai : toutes étapes, API 26/35, widget, signature jetable et
continuité de mise à jour. [Radar 51016852039](https://github.com/Zanymonkey/Orion/actions/runs/51016852039)
réussi à 09:00 UTC, 329 titres, SEC 40, 4/5 sources, GlobeNewswire 403 avec délai
jusqu’à 23:00:29 UTC ; [TWSE 50854059808](https://github.com/Zanymonkey/Orion/actions/runs/50854059808)
réussi le 21 décembre. 304 artefacts recensés, quota global inaccessible.
Runners standard publics gratuits (https://docs.github.com/en/actions/concepts/billing-and-usage),
licence TWSE 11549 (https://data.gov.tw/en/datasets/11549) revérifiées. Aucun
achat, nouvelle permission, dépendance, horaire, rétention ou publication de cours.
Candidat distribution code 6 distinct inchangé, CI push 50656459130 réussie ;
aucune signature durable ni essai physique vérifié. Pas d’alerte automatique TWSE brute.
Suite : contrôler la CI push exacte de ce candidat, revoir diff et conflits avant
fusion, puis CI main ; poursuivre la distribution unique séparément. V1 non livrée.
