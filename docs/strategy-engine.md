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


### 20 décembre 2026 — métriques Python finies (candidat)

PR #186 intégrée sur `f3cdf69f792ba1909d68cde6d16a9e53b0cc3105` après revue exacte de `fd0de105073b73c69333bd5d0bd9727cb541f8c6` et [CI Android push 50685368913](https://github.com/Zanymonkey/Orion/actions/runs/50685368913) entièrement réussie. Divergence main limitée à data/radar.json ; [CI main 50691325901](https://github.com/Zanymonkey/Orion/actions/runs/50691325901) en cours, aucune relance. Six workflows relus (configuration et déclencheurs), aucune autre PR ouverte au relevé.

Les métriques Python acceptaient un taux sans risque ou un nombre de périodes NaN et pouvaient renvoyer des résultats non finis. Refus explicite des paramètres non finis, des intermédiaires et résultats non finis, conversion des dépassements numériques en ValueError. Les métriques indéfinies par absence de volatilité ou de déviation baissière restent None. Formules et comportement nominal inchangés ; pas de changement de backtest Java/PWA, d'interface ou de signal. Deux défauts reproduits sur l'extrait de fonction, trois tests locaux réussis (36 combinaisons nominales comparées, six paramètres non finis, quatre cas extrêmes), régressions ajoutées à la suite Python existante. Git direct DNS indisponible ; tests locaux sur extrait, CI complète Python et Android exacte requise avant fusion.

Radar [50688755624](https://github.com/Zanymonkey/Orion/actions/runs/50688755624) planifié réussi, publication 22:29 UTC : 180 titres, quatre sources sur cinq, SEC 40. GlobeNewswire a de nouveau répondu 403 après expiration du délai ; prochaine tentative au plus tôt le 21 décembre à 22:29:48 UTC. Ne pas contourner. Intervalle planifié précédent 3 h 58. TWSE indépendant [50313797202](https://github.com/Zanymonkey/Orion/actions/runs/50313797202) réussi le 18 décembre. Dépôt public, runners standard https://docs.github.com/en/actions/concepts/billing-and-usage gratuits et licence https://data.gov.tw/en/datasets/11549 revérifiés. Quota global inaccessible ; aucun achat, permission, dépendance, horaire, fournisseur ou donnée tierce ajouté.

Code 6 seul candidat distribution `73175a65cc78af1fb262879b4c39546b67416c4a` ; [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie, étapes vérifiées. Aucune release publique, aucun poste privé ou certificat durable ni essai physique nouvellement vérifié. Aucun dossier concurrent ni relance de signature. Codes 3/4/5 exclus, alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du lot et main, poursuivre intégration financière et résilience, signature locale sur poste privé approuvé puis test physique. V1 non livrée.
