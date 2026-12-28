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


## 22 décembre 2026 — journal local des trades simulés (candidat)

PR #217 déjà intégrée sur `e07cec7429187b2d2c3ada04a82962b1079338a3`. CI exacte push [51027402568](https://github.com/Zanymonkey/Orion/actions/runs/51027402568) et CI main [51032968995](https://github.com/Zanymonkey/Orion/actions/runs/51032968995) réussies : parité Java/Python, lint, compilation, signature jetable, émulateurs API 26/35, widget et continuité de mise à jour. Aucun PR ouvert au relevé initial ; six workflows relus.

Le rapport affiche les dix derniers trades simulés clôturés avec dates d’entrée et sortie, PnL net dans la devise du fichier, ordre du plus récent au plus ancien et compteur explicite des trades non affichés. L’absence de trades est expliquée. Le journal est local, borné, sans nouvelle collecte ni modification du moteur, des seuils, du portefeuille réel ou du candidat de distribution. Les statistiques agrégées continuent à inclure tous les trades clôturés. Six assertions locales réussies sur la méthode isolée avec record Trade identique, cible Java 17 ; tests intégrés et instrumentation à confirmer en CI exacte. Git direct DNS indisponible, Gradle et ADB absents ; aucun essai physique.

Radar planifié [51016852039](https://github.com/Zanymonkey/Orion/actions/runs/51016852039) réussi à 09:00 UTC, 329 titres, SEC 40, 4/5 sources, GlobeNewswire 403 et pause jusqu’à 23:00:29 UTC ; TWSE indépendant [50854059808](https://github.com/Zanymonkey/Orion/actions/runs/50854059808) réussi le 21 décembre. Cadence planifiée irrégulière. 302 artefacts recensés, quota global inaccessible. Dépôt public, runners standards, aucune dépense, nouvelle permission, dépendance, horaire, rétention ou publication de données. Documentation de gratuité : https://docs.github.com/en/actions/concepts/billing-and-usage.

Candidat distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intact, CI push [50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie. Aucune release GitHub ni nouvelle preuve accessible de signature durable ou essai physique. Poste privé approuvé sous garde du propriétaire ou signature locale requis ; jamais de transmission de clé ou mot de passe, aucun dossier concurrent ni désinstallation. Aucune alerte automatique TWSE brute. Suite : contrôler diff, conflits et CI exacte du nouveau candidat, puis main ; poursuivre la distribution unique séparément. V1 non livrée.


## 28 décembre 2026 — synthèse et journal simulés PWA (candidat main)

Reprise main `1e9def31cb26af4fd36c36977e0a2e362b713bab`, #275 déjà fusionnée, [CI push 52280170751](https://github.com/Zanymonkey/Orion/actions/runs/52280170751) et [CI main 52285059649](https://github.com/Zanymonkey/Orion/actions/runs/52285059649) réussies ; [CI Android main 52279916840](https://github.com/Zanymonkey/Orion/actions/runs/52279916840) réussie, étapes API 26/35, widget, signature jetable et continuité vérifiées. Six workflows consultés, aucune PR ouverte au relevé initial.

La PWA affiche le capital fictif final, le nombre de trades clôturés gagnants/perdants/neutres, leur PnL net, taux de réussite et facteur de profit, et les dix derniers trades simulés avec dates et devise. Le taux inclut les neutres ; aucun ratio indéfini remplacé par zéro. La position ouverte reste incluse dans l'équité mais exclue du journal clôturé. Pas de changement du moteur de stratégie, des conditions d'admissibilité, des positions réelles ou de la collecte. Shell version 35. Private backtest: 52 checks passed exécuté dans un moteur JavaScript isolé sur les sources candidates exactes, syntaxe app.js et sw.js contrôlée. Assertions de parité supplémentaires sur fixtures Python dans la CI existante ; CI exacte requise, aucun navigateur ni appareil physique testé.

Radar planifié [52270307953](https://github.com/Zanymonkey/Orion/actions/runs/52270307953) réussi le 28 décembre à 09:53 UTC, 500 titres, 4/5 sources, SEC 40, GlobeNewswire 403 et pause jusqu'à 16:18 UTC respectée. TWSE indépendant dernier contrôle précédemment connu 51804263497, liste filtrée inaccessible, cadence irrégulière. Dépôt public, push autorisé, runners standard gratuits https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiés ; quota global inaccessible. Aucun achat, permission, dépendance, horaire, rétention, source ou données tierces ajouté.

Distribution code 6 distincte inchangée, CI push [50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie ; aucune release GitHub ni nouvelle preuve accessible de signature durable. Poste privé approuvé sous garde du propriétaire ou signature locale requis ; jamais de transmission de clé ou mot de passe, aucun dossier concurrent ni réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte et diff/conflits avant fusion, puis main ; continuer les parcours financiers natifs et distribution séparément. V1 Android non livrée.
