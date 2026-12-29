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


### 28 décembre — correction de la CI PWA #276

CI push [52289393555](https://github.com/Zanymonkey/Orion/actions/runs/52289393555) sur `5cf336918e4ea35a369805851ffcf3665a30b7b2` : suite Python réussie, deux échecs du test de cache PWA (fixtures restées en v34 après passage en v35). Pas de fusion. Le test tire désormais la version attendue du HTML indépendamment du service worker, contrôle les quatre scripts, les versions précédente et suivante, et la suppression de deux caches obsolètes sans supprimer le cache actif ni les caches étrangers. Aucun changement de production. Quatre tests de shell isolés reproduits localement sous Node 22 sur le worker candidat et les mêmes URLs HTML ; contrôle négatif avec un worker v34 et HTML v35 effectivement rejeté. La suite intégrale et la parité Python restent à vérifier sur la CI exacte du correctif. Git direct DNS indisponible.

Main relevée `47aadb9cdfd2625584bd83736e3d9baea80ae832` (écart limité aux trois fichiers publics de bulletins), CI main Python 52285059649 et Android 52279916840 réussies ; six workflows consultés, seule PR #276 ouverte au relevé. Radar relevé 28 décembre 12:02 UTC : 500 titres, 4/5 sources, SEC 40, TWSE 18415 valide, GlobeNewswire en pause jusqu'à 16:18 UTC, aucune relance. Dernier Radar planifié 52270307953 réussi ; liste filtrée TWSE indépendant non accessible, dernier contrôle connu non revalidé. 174 artefacts recensés, quota global inaccessible ; dépôt public avec push autorisé, runners standard gratuits et licence TWSE 11549 revérifiés (liens ci-dessus). Aucun achat, permission, dépendance, horaire, source ni données ajoutés.

Candidat de distribution code 6 inchangé : CI push 50656459130 réussie, aucune release GitHub, aucune preuve nouvelle accessible de signature durable ni essai physique. Poste privé approuvé sous garde du propriétaire ou signature locale requis ; jamais de clé ni mot de passe transmis, aucune réinstallation. Alertes TWSE brutes toujours désactivées. Suite : vérifier CI exacte du correctif, examiner diff et conflits, fusionner seulement si verte, puis contrôler main. Distribution séparée ; V1 Android non livrée.


### 28 décembre — base de prix explicite et parité Android/PWA (candidat main)

Reprise sur main `40aa746bca9d2c200bf5ba89734ccad633ab92e4`, PR #276 fusionnée ; CI push post-fusion [52300457394](https://github.com/Zanymonkey/Orion/actions/runs/52300457394) réussie. Aucune PR ouverte au relevé initial ; six workflows consultés, permissions et runners inchangés.

La PWA assimilait un champ JSON price_basis:null à une absence, ce qui autorisait le backtest ou le plan si adjusted:true. Android distingue JSONObject.NULL d'un champ absent et traite les déclarations inconnues comme non certifiées. Le candidat conserve la consultation descriptive mais bloque le plan, le backtest et la référence brute pour une base explicitement inconnue. Les anciens exports ajustés sans champ price_basis et les exports explicitement bruts valides restent compatibles ; aucune modification des calculs, des positions, de la collecte ou des alertes TWSE. Shell PWA v36. Treize assertions locales isolées de la règle et une reproduction de l'ancien défaut réussies sous Node 22 ; régressions ajoutées dans les suites d'import et de backtest. Git direct DNS indisponible : suite intégrale et tests de cache à confirmer sur la CI exacte du candidat, aucun navigateur physique testé.

Radar observé le 28 décembre à 12:02 UTC : 500 titres, 4/5 sources, SEC 40, TWSE 18415 valide, GlobeNewswire 403 et pause jusqu'à 16:18 UTC respectée ; dernier Radar planifié [52270307953](https://github.com/Zanymonkey/Orion/actions/runs/52270307953) réussi le 28 décembre à 09:53 UTC. Contrôle TWSE indépendant [51804263497](https://github.com/Zanymonkey/Orion/actions/runs/51804263497) réussi le 25 décembre, aucun plus récent dans les 20 derniers runs planifiés ; cadence irrégulière. Dépôt public, push autorisé, runners standard gratuits https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiés ; quota global inaccessible. Aucun achat, permission, dépendance, horaire, source ou donnée tierce ajouté.

Distribution code 6 distincte : CI push [50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie, étapes API 26/35, widget, signature jetable et mise à jour vérifiées ; aucune release GitHub ni nouvelle preuve accessible de signature durable. Poste privé approuvé sous garde du propriétaire ou signature locale requis ; jamais de transmission de clé ou mot de passe, aucun dossier concurrent ni réinstallation. Suite : vérifier CI exacte du candidat, diff et conflits avant fusion, puis main ; poursuivre parcours natifs et distribution séparément. V1 Android non livrée.


### 28 décembre — précision des quantités simulées (candidat main)

Reprise sur main `2835a5ed9c7ac47f425601b0f4d1ccbb7efeccc1`, aucune PR ouverte, #277 fusionnée. [CI Python post-fusion 52309516181](https://github.com/Zanymonkey/Orion/actions/runs/52309516181) et [Radar main 52310341021](https://github.com/Zanymonkey/Orion/actions/runs/52310341021) réussis. Six workflows consultés, dépôt public avec push autorisé.

Le backtest PWA rejetait déjà une quantité entière au-delà de 2^53−1 ; Android et Python acceptaient une quantité dont les unités consécutives ne sont plus distinguables avec leurs calculs de prix en binary64. Le candidat aligne la borne sans modifier le budget, les frais, le calcul du signal ou les seuils habituels. L'analyse Android reste disponible si seule la simulation échoue. Fixture synthétique de prix très faibles ajoutée dans les trois moteurs. Tests complets requis par les CI push exactes avant fusion. Git direct DNS indisponible. Aucun appareil physique testé.

Radar observé le 28 décembre à 12:02 UTC : 500 titres, 4/5 sources, SEC 40, TWSE 18415 valide, TPEX 18418 valide (3 identités), GlobeNewswire 403 et pause jusqu'à 16:18 UTC respectée. Dernier Radar planifié [52270307953](https://github.com/Zanymonkey/Orion/actions/runs/52270307953) et dernier contrôle TWSE indépendant [51804263497](https://github.com/Zanymonkey/Orion/actions/runs/51804263497) réussis ; cadence irrégulière. 170 artefacts recensés, quota global inaccessible ; gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiées. Aucun achat, permission, dépendance, horaire, source ou donnée tierce ajouté.

Code 6 distribution `73175a65cc78af1fb262879b4c39546b67416c4a` intact ; [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie. Aucune release GitHub ni nouvelle preuve accessible de signature durable ou essai physique. Poste privé approuvé sous garde du propriétaire ou signature locale requis ; jamais de clé ni mot de passe transmis, aucun dossier concurrent ni réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier les deux CI push exactes, relire diff et conflits avant fusion puis contrôler main. Ensuite corriger l'affichage PWA des faibles niveaux de prix arrondis à zéro (sans modifier les calculs). Distribution séparée ; V1 Android non livrée.


### 28 décembre — affichage des très petits cours PWA (candidat main)

#278 fusionnée sur `c88034fff552a56545f1576e96b38baef6cb7d00` après revue de `3fddc8860cc995c34af241279ccaee6cba3f9770`, [CI Python/PWA 52320722161](https://github.com/Zanymonkey/Orion/actions/runs/52320722161) et [CI Android 52320722229](https://github.com/Zanymonkey/Orion/actions/runs/52320722229) réussies ; étapes de compilation, API 26/35, widget, signature jetable et continuité vérifiées. Divergence de base limitée aux trois fichiers publics de bulletins. [CI main Android 52330768823](https://github.com/Zanymonkey/Orion/actions/runs/52330768823) et [Python 52330768788](https://github.com/Zanymonkey/Orion/actions/runs/52330768788) encore en cours/attente au relevé, non relancées. Six workflows consultés, aucune PR ouverte au départ.

Les prix, niveaux techniques et montants simulés PWA utilisent désormais le même formateur explicite : notation scientifique pour les très faibles ou très grandes valeurs, valeurs non finies/absentes indisponibles, zéro exact conservé. Aucun changement de calcul, de stratégie, de devise ou de source ; les valeurs affichées restent arrondies. Version du cache applicatif 37 cohérente. Huit contrôles isolés JavaScript du formateur réussis ; neuf assertions ajoutées au test de backtest existant, suite complète et CI push exacte requises avant fusion. Aucun essai physique.

Radar observé le 28 décembre à 15:00 UTC : 500 titres, 4/5 sources, SEC 40, TWSE 18415 valide, GlobeNewswire 403 et pause jusqu'à 16:18 UTC respectée au relevé. Derniers runs planifiés distincts [Radar 52270307953](https://github.com/Zanymonkey/Orion/actions/runs/52270307953) et [TWSE 51804263497](https://github.com/Zanymonkey/Orion/actions/runs/51804263497) réussis ; cadence irrégulière. 169 artefacts recensés, quota global inaccessible ; dépôt public, push autorisé, gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiées. Aucun achat, permission, dépendance, horaire, source ou donnée tierce ajouté.

Code 6 distribution `73175a65cc78af1fb262879b4c39546b67416c4a` intact ; [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie et étapes vérifiées. Aucune release GitHub ni nouvelle preuve accessible de signature durable ou essai physique. Poste privé approuvé sous garde du propriétaire ou signature locale requis ; jamais de clé ni mot de passe transmis, aucun dossier concurrent ni réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du candidat, diff et conflits, puis main ; privilégier ensuite les parcours natifs intégrés et la distribution distincte. V1 Android non livrée.


## 29 décembre — détail des exécutions simulées Android (candidat main)

Reprise main `7c04a1740f026e8165b1c15b14de302727a584f8` après fusion #299, SHA revu `50ce69e8be218be32f63ffd2808cc968d199ef99`, [CI push 52545867533](https://github.com/Zanymonkey/Orion/actions/runs/52545867533) verte : compilation, lint, parité, signature jetable, émulateurs API 26/35, widget et continuité de mise à jour. CI main précédente 52545487272 verte. Divergence limitée aux trois fichiers publics de bulletins, fusion REST clean ; [CI main 52557437539](https://github.com/Zanymonkey/Orion/actions/runs/52557437539) en cours au relevé, non relancée. Six workflows consultés, aucune PR ouverte après fusion.

Le journal du rapport local indique pour les dix trades clôturés les plus récents la quantité entière réellement simulée, le cours d'entrée, celui de sortie et le motif exact : stop ou objectif en séance, stop franchi à l'ouverture au cours d'ouverture, ou objectif franchi à l'ouverture avec prix limité à l'objectif. L'ordre des branches, les frais, le PnL, les tailles, les signaux et la priorité au stop sont inchangés ; aucune position réelle ni ordre. Quatre scénarios de sortie, avec et sans frais, ajoutés au test Java existant ; 13 contrôles structurels réussis avant publication. Git direct DNS indisponible, Gradle/ADB absents ; exécution Java/Android complète requise, aucun test physique revendiqué.

Radar observé le 29 décembre à 15:01 UTC : 500 titres, 4/5 sources, SEC 40, TWSE 18415 et TPEX 18418 valides. GlobeNewswire 403, délai jusqu'à 17:00:45 UTC respecté. Derniers runs planifiés distincts Radar 52522685759 (29 décembre) et TWSE 52354271829 (28 décembre) verts, cadence irrégulière. Dépôt public, droits push, 177 artefacts recensés, quota global inaccessible ; gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiées. Aucun achat, permission, dépendance, horaire, source ou donnée tierce supplémentaire.

Distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intacte, CI push 50656459130 verte, aucune release GitHub ni nouvelle preuve accessible de signature durable. Poste privé approuvé sous garde du propriétaire ou signature locale requis, jamais de transmission de clé ou mot de passe ; essai physique ensuite. Aucun dossier concurrent ni réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du candidat, puis main ; poursuivre parcours financiers et collecte séparément de la distribution. V1 non livrée.


## 29 décembre — parité détaillée des exécutions simulées (candidat main)

Reprise sur main `c43c49483709b57cd20beb901570043c36fdd700`. #300 et #301 déjà fusionnées, CI push respectives [52557850753](https://github.com/Zanymonkey/Orion/actions/runs/52557850753) (relance réussie) et [52568444196](https://github.com/Zanymonkey/Orion/actions/runs/52568444196) vertes ; étapes de compilation, lint, signature jetable, émulateurs API 26/35, widget et continuité vérifiées. CI main [52574886175](https://github.com/Zanymonkey/Orion/actions/runs/52574886175) verte. Aucune PR ouverte au relevé initial ; six workflows consultés, aucune relance. La cause du défaut intermittent du sélecteur n'est pas établie.

Le moteur Python de référence expose les mêmes champs additionnels que le journal Android : quantité entière, prix d'entrée et de sortie, motif STOP_GAP, TARGET_GAP, STOP ou TARGET. Les anciens champs sont conservés sans changement de règles, de frais, de PnL ou de stratégie. Le harnais Java/Python compare désormais dates, quantité exacte, prix, PnL et motif, avec ajout du gap objectif aux fixtures existantes. Aucun changement de production Android/PWA, aucune position réelle ni ordre. Dix scénarios synthétiques Python locaux (quatre motifs et position ouverte, avec/sans frais) vérifient les nouveaux champs et l'égalité intégrale des anciens résultats ; sources locales de référence vérifiées par empreintes Git. CI intégrale Python/PWA et Android nécessaire avant fusion. Git direct DNS indisponible, Gradle absent ; aucun essai physique.

Radar le 29 décembre 15:01 UTC : 500 titres, 4/5 sources, SEC 40, TWSE 18415 et TPEX 18418 valides. GlobeNewswire 403, dernier délai jusqu'à 17:00:45 UTC ; aucune requête manuelle ni contournement. Derniers runs planifiés distincts Radar [52522685759](https://github.com/Zanymonkey/Orion/actions/runs/52522685759) et TWSE [52557689753](https://github.com/Zanymonkey/Orion/actions/runs/52557689753) verts ; cadence irrégulière (deux Radar planifiés observés ce jour au relevé). Dépôt public, droits push, 181 artefacts recensés, quota global inaccessible ; gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiées. Aucun achat, permission, dépendance, horaire, rétention, source ni données tiers ajoutés.

Distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intacte, CI push [50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) verte, aucune release GitHub ni nouvelle preuve accessible de signature durable. Poste privé approuvé sous garde du propriétaire ou signature locale requis ; jamais de transmission de clé ou mot de passe ; essai physique ensuite. Aucun dossier concurrent ni réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier les deux CI push exactes, revoir le diff et les conflits avant fusion, puis contrôler main ; poursuivre les parcours natifs et la collecte en parallèle du circuit de distribution. V1 non livrée.


## 29 décembre — détail des exécutions simulées PWA (candidat main)

Reprise main `dbc01e4e429ed3d76b1378babc6603973bf6e2dd` après fusion #302. CI push exacte [Android 52579945151](https://github.com/Zanymonkey/Orion/actions/runs/52579945151) et [Python/PWA 52579945181](https://github.com/Zanymonkey/Orion/actions/runs/52579945181) vertes ; étapes vérifiées, émulateurs API 26/35, widget natif, signature jetable et continuité. Divergence de main limitée aux trois fichiers publics de bulletins. CI main [Android 52590778255](https://github.com/Zanymonkey/Orion/actions/runs/52590778255) en cours et [Python 52590778183](https://github.com/Zanymonkey/Orion/actions/runs/52590778183) verte au relevé. Six workflows consultés, aucune PR ouverte après fusion.

La PWA affiche maintenant le même journal détaillé que le moteur Android : quantité entière, prix exécutés à l'entrée et à la sortie, motif de clôture et PnL net, sans arrondir les détails d'exécution. Toujours dix transactions closes les plus récentes ; position finale ouverte exclue. Les règles de simulation, frais, filtre sur séries ajustées et confidentialité restent inchangés. Le harnais PWA/Python vérifie les champs et ajoute le gap objectif. Version du shell PWA 38 coordonnée entre HTML et service worker. Private backtest: 92 checks passed dans l'isolat JavaScript sur les sources candidates exactes, cinq scénarios supplémentaires vérifient l'égalité des anciens résultats ; syntaxe app.js et sw.js contrôlée sans exécution navigateur. CI complète requise, aucun test physique ni navigateur revendiqué. Aucun changement de production Android.

Radar observé le 29 décembre à 18:01 UTC : 500 titres, 5/5 sources opérationnelles, SEC 40, GlobeNewswire 20 (reprise observée après le délai, aucune requête manuelle), TWSE 18415 et TPEX 18418 valides. Derniers runs planifiés distincts [Radar 52522685759](https://github.com/Zanymonkey/Orion/actions/runs/52522685759) et [TWSE 52557689753](https://github.com/Zanymonkey/Orion/actions/runs/52557689753) réussis ; cadence irrégulière, reprise GlobeNewswire constatée sur le fichier publié et non attribuée à un run planifié. Dépôt public, droits push, 182 artefacts recensés, quota global inaccessible ; gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiées. Aucun achat, permission, dépendance, horaire, rétention, source ni données tiers ajoutés.

Distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intacte, CI push [50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) verte, aucune release GitHub ni nouvelle preuve accessible de signature durable. Poste privé approuvé sous garde du propriétaire ou signature locale requis ; jamais de transmission de clé ou mot de passe ; essai physique ensuite. Aucun dossier concurrent ni réinstallation. Alertes automatiques TWSE brutes désactivées. Git direct DNS indisponible. Suite : vérifier CI exacte PWA, puis main Android ; poursuivre les parcours natifs sans toucher au candidat de distribution. V1 non livrée.


## 29 décembre — position finale simulée détaillée (candidat main)

Reprise sur main `95ceb939ec063b1d0e201c111991993030c6fa55`, aucune PR ouverte au relevé. #303 fusionnée ; CI Python/PWA main [52591288210](https://github.com/Zanymonkey/Orion/actions/runs/52591288210) verte et CI Android main précédente [52590778255](https://github.com/Zanymonkey/Orion/actions/runs/52590778255) verte (étapes API 26/35, widget, signature jetable et mise à jour contrôlées). Six workflows consultés, aucune relance.

Le rapport de backtest natif détaille la position simulée encore ouverte à la dernière observation : date d'entrée, date de valorisation, quantité, prix exécuté, seuils historiques, dernière clôture, valeur nette estimée et PnL latent après frais. Le calcul reprend exactement la valorisation existante ; ne modifie ni les signaux ni le capital, le journal des trades clôturés ou ses statistiques. Aucun cours actuel, ordre ou position réelle. Tests synthétiques ajoutés avec et sans frais, absence de position et quatre motifs de sortie existants. 7 remplacements uniques contrôlés avant publication ; CI Android intégrale requise (Git direct DNS indisponible, Gradle absent). Aucun test physique revendiqué.

Radar observé à 18:01 UTC : 500 titres, 5/5 sources, SEC 40, GlobeNewswire 20, TWSE 18415 et TPEX 18418 valides. Derniers runs planifiés distincts Radar [52522685759](https://github.com/Zanymonkey/Orion/actions/runs/52522685759) et TWSE [52557689753](https://github.com/Zanymonkey/Orion/actions/runs/52557689753) verts ; cadence Radar irrégulière. Run push [52591845736](https://github.com/Zanymonkey/Orion/actions/runs/52591845736) vert mais collecte explicitement ignorée : ne constitue pas une nouvelle collecte. Dépôt public, droits push, 183 artefacts recensés, quota global inaccessible ; gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiées. Aucun achat, permission, dépendance, horaire, rétention, source ou donnée tierce supplémentaire.

Distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intacte, CI push [50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) verte, aucune release GitHub ni nouvelle preuve accessible de signature durable. Poste privé approuvé sous garde du propriétaire ou signature locale requis ; jamais de transmission de clé ou mot de passe ; essai physique ensuite. Aucun dossier concurrent ni réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte et diff avant fusion, puis main ; aligner la restitution Python/PWA et poursuivre parcours natifs indépendamment de la distribution. V1 non livrée.


### 29 décembre — correction du scénario de réentrée (#304)

Reprise main `4e33a01de74841bb9d8e3a64a0ee109042faa55f`, divergence limitée aux trois fichiers de bulletin, seule PR ouverte #304. [CI push 52601423748](https://github.com/Zanymonkey/Orion/actions/runs/52601423748) sur `ec1c66af480e6399deba6f00b937b8dad1f91d7e` rouge à l'étape de parité : PriceResearchAuditCheck, ligne 36, assertion erronée « Closed execution cannot be reported as an open mark ». Le stop en séance clôture le premier trade mais la stratégie existante peut légitimement reprendre une nouvelle position le lendemain. Les trois autres scénarios restent clôturés sans position finale. Une reproduction indépendante du calcul sur les cinq fixtures, avec et sans frais (10 cas), confirme cette distinction. Le test exige maintenant une nouvelle entrée datée après la clôture, 9 unités à 110, stop 99, objectif 132, rapprochement de l'équité finale avec PnL réalisé et latent et libellé non réalisé. Les trois cas sans réentrée, les assertions d'exécution existantes et le cas exclusivement ouvert restent testés. Aucun changement de production ni affaiblissement des règles financières. CI Android exacte requise ; pas de fusion sur la CI rouge, pas de relance de l'ancien SHA. Git direct DNS indisponible ; reproduction indépendante, pas d'exécution de la suite Java complète localement à ce stade.

Radar planifié [52610910306](https://github.com/Zanymonkey/Orion/actions/runs/52610910306) réussi, étapes collecte/publication vérifiées. Bulletin du 29 décembre 20:49:45 UTC : 500 titres, 4/5 sources, SEC 40, TWSE 18415 valide, GlobeNewswire à nouveau HTTP 403 (dernière réussite 18:01:17 UTC ; retry_after 30 décembre 20:49:45 UTC). Respecter ce délai, ne pas forcer de nouvelle collecte ; conservation du dernier résultat valide à vérifier. TWSE planifié indépendant [52557689753](https://github.com/Zanymonkey/Orion/actions/runs/52557689753) vert. Six workflows consultés, runners publics standard, droits push, 183 artefacts recensés, quota global inaccessible. Gratuité https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiées. Aucun achat, horaire, permission, dépendance, fournisseur ou donnée tierce supplémentaire.

Distribution code 6 inchangée, CI push [50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) verte, aucune release GitHub ; aucune nouvelle preuve de signature durable ni de test physique accessible. Ne pas publier de clé ou demander de mot de passe, pas de dossier concurrent. Suite : vérifier CI exacte du correctif #304, diff et conflits avant fusion, puis main ; poursuivre la parité des positions finales et le parcours natif, sans toucher à la distribution. V1 non livrée.


## 29 décembre — position finale simulée : parité Python, Android et PWA (candidat main)

#304 fusionnée sur `f607baa3ece187728bb291607bf3495c1456925b` après revue de `f361422255f6329ab9386a89786ec6ac4b056a7a`, [CI push 52611971554](https://github.com/Zanymonkey/Orion/actions/runs/52611971554) verte (étapes API 26/35, widget, signature jetable et mise à jour vérifiées). Divergence de main limitée aux trois fichiers de bulletin, API REST mergeable=true, mergeable_state=clean. [CI main 52622695480](https://github.com/Zanymonkey/Orion/actions/runs/52622695480) en cours au relevé, non relancée. Six workflows consultés, aucune PR ouverte après fusion. Base effective `bf21bdc34db52f76f845115f91185e6143679e14`, seuls fichiers publics de publication modifiés depuis la fusion.

Le moteur Python de référence et la PWA exposent maintenant les mêmes champs de position finale simulée que le moteur Android : dates d'entrée et de valorisation, quantité, prix exécuté, stop et objectif historiques, dernière clôture, valeur nette estimée et PnL latent. Le rapport PWA distingue explicitement cette valeur historique du journal clôturé et des positions réelles ; cache du shell version 39. Le harnais Java/Python compare les champs et l'absence de position, et les fixtures PWA/Python les comparent aussi. Aucun changement de stratégie, de consentement, de seuil, de frais ou de valorisation existante.

Tests locaux : 12 scénarios Python (avec/sans frais) et 6 scénarios Node, comparaison exacte de tous les anciens champs et rapprochement de l'équité finale, y compris réentrée après stop ; syntaxe Node validée. Les copies des sources de base ont les empreintes Git exactes. Empreintes des moteurs modifiés testés : Python `9360cfb9a611932a0b36c91556858bf515f537d2`, JavaScript `7768e2300e31d6aab6f2a550af02fa0a26e25abd`. CI complète Python/PWA et Android nécessaire avant fusion. Pas d'essai physique ou navigateur réel. Git direct DNS indisponible.

Radar planifié [52610910306](https://github.com/Zanymonkey/Orion/actions/runs/52610910306) vert le 29 décembre à 20:49 UTC, 500 titres, 4/5 sources, SEC 40, TWSE 18415 et TPEX 18418 valides. GlobeNewswire 403 : dernière réussite 18:01 UTC, délai de reprise jusqu'au 30 décembre 20:49 UTC ; ne pas forcer. TWSE planifié indépendant [52557689753](https://github.com/Zanymonkey/Orion/actions/runs/52557689753) vert. Dépôt public, droits push, 185 artefacts recensés, quota global inaccessible ; gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiées. Aucun achat, permission, dépendance, horaire, rétention, source ni données tiers ajoutés.

Candidat de distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intact ; [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie, étapes vérifiées. Aucune release GitHub, aucune nouvelle preuve accessible de signature durable ni essai physique. Poste privé approuvé sous garde du propriétaire ou signature locale requis ; jamais de transmission de clé ou mot de passe, aucun dossier concurrent ni réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du candidat et main, poursuivre intégration native et données autorisées, distinctement de la distribution. V1 non livrée.
