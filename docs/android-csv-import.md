# Import direct d’un CSV OHLC dans Android

Dans **Analyse technique locale**, choisir **Importer un CSV de cours**,
puis renseigner l’identifiant du titre (de préférence PLACE:TICKER), la
devise et la provenance. Ne cocher l’ajustement que si le fournisseur
documente l’ajustement des **quatre** prix. Un CSV issu d’une série de
cours non ajustés n’est pas transformé en série ajustée par l’application.
Le bouton d’import JSON fonctionne comme auparavant.

Le fichier UTF‑8 (BOM accepté) doit contenir 15 à 20 000 séances
quotidiennes d’un seul titre, chacune avec des prix OHLC positifs et
cohérents. L’en-tête est **date,open,high,low,close**, avec une éventuelle
colonne finale **volume** ignorée. Dates ISO AAAA-MM-JJ, point décimal,
séparateur virgule ou point-virgule ; guillemets doubles autour des champs
sans échappement ni champ multiligne. Les dates peuvent être dans le
désordre, mais ni futures ni en double. Taille maximale de 5 Mo.

Le fichier est lu localement depuis le sélecteur Android, sans copie
persistante ni transmission ; le SHA‑256 porte sur les octets du CSV
original. Le calcul et l’association d’une clôture à une position
utilisent les mêmes vérifications que pour JSON. Importer seulement les
données dont l’usage est autorisé. Aucun acteur ni prix synthétique ne
doit être présenté comme une cotation réelle.

## Déclarations JSON et reprise du 15 décembre 2026

Le JSON historique avec `adjusted: true` et sans `price_basis` reste
compatible. Pour une clôture brute, les deux champs `adjusted: false`
(booléen) et `price_basis: "raw"` sont requis. Une déclaration brute
contradictoire ou incomplète est refusée avant analyse. Une base explicite
non reconnue reste consultable, mais sans plan ajusté, backtest ajusté,
partage d'une stratégie ajustée ni association à une position.
Les fichiers sans déclaration explicite restent consultables selon le
contrat existant. Aucun de ces champs ne certifie le fournisseur.

Reprise depuis main `f431c7835e711657b2cdb41ccd8df50f8771689d`, PR 37 fusionnée, aucun PR ouvert au
contrôle initial. La [CI Android principale 49497542150](https://github.com/Zanymonkey/Orion/actions/runs/49497542150)
est verte (API 26/35, widget, continuité et répétition de signature).
Douze contrôles Java du nouveau classificateur réussis localement avec
`javac --release 17`. Les contrôles Android intégrés et la compilation
complète du candidat doivent encore réussir avant fusion. Aucun SDK
Android local, aucun fichier de cours réel, téléphone physique ou clé
permanente utilisé. Pas de nouvelle source, permission, dépendance,
rétention ou planification. Runners publics standard gratuits selon
https://docs.github.com/en/actions/concepts/billing-and-usage ; quota de
stockage du compte non accessible.

Prochaine reprise : vérifier le SHA et la CI de ce candidat, puis
poursuivre la validation du parcours autorisé de bout en bout et la
distribution avec clé détenue en privé. Ne pas activer les alertes
automatiques sur les clôtures TWSE brutes.

## Validation commune CSV et JSON — reprise du 15 décembre 2026

Les deux formats refusent les octets UTF-8 invalides (BOM accepté ;
SHA-256 calculé sur les octets d’origine, BOM inclus), les dates impossibles,
l’année zéro et les dates
postérieures à la date UTC de la lecture. Le JSON doit conserver l’ordre
chronologique strict : dates en double et valeurs OHLC incohérentes sont
refusées avant qu’un rapport, une position ou un widget puisse les utiliser.
Cela ne confirme pas que la séance du jour est clôturée, ni les droits,
la devise ou l’ajustement déclarés par le fournisseur.

Reprise depuis main `aaf7eb34be662f37093afebd4a3d65551cfec259`, PR 38 fusionnée, aucun PR ouvert au
contrôle initial. [CI principale 49507119066](https://github.com/Zanymonkey/Orion/actions/runs/49507119066)
verte, API 26/35, widget et continuité. Onze contrôles Java du composant
commun réussis localement avec `javac --release 17`. Les contrôles
instrumentés et la compilation Android complète du candidat restent à
confirmer avant fusion. Pas de SDK Android local, de fichier de cours réel,
de test physique, de clé permanente ni de nouveau fournisseur, horaire,
permission ou dépendance. Runners publics standard gratuits selon
https://docs.github.com/en/actions/concepts/billing-and-usage ; quota de
stockage du compte non accessible. Pas de modification de la rétention.
Prochaine reprise : vérifier la CI du candidat, puis privilégier un
parcours autorisé avec données réelles non redistribuées et la distribution
avec une clé privée détenue par l’utilisateur. Ne pas activer les alertes
sur clôtures TWSE brutes.

### Jeu d’essai historique réel et inutilisable comme flux courant

Le test Android utilise 90 séances AAPL (Nasdaq, USD) du 18 octobre 2012
au 1er mars 2013, extraites de [Quandl WIKI Prices via Bokeh](https://github.com/bokeh/bokeh_sampledata/blob/d15511fb06b9bad0278af177bbcb82648764334c/src/bokeh_sampledata/_data/stocks.csv.gz).
[L’inventaire Bokeh](https://github.com/bokeh/bokeh_sampledata/blob/d15511fb06b9bad0278af177bbcb82648764334c/licenses/datasets.json)
attribue ces données à Quandl WIKI, copie archivée fournie par
`marketneutral`, et documente les droits du domaine public. Le gzip
d’origine a été vérifié avec SHA-256
`5abadf99b2d394f920120a27de6f0df129859d71d4cfb0bf661bcc99446ab1fd`.
On a filtré AAPL et conservé date, OHLC brut et volume, sans la colonne
de clôture ajustée. Le JSON a été produit avec le convertisseur ORION
(`--raw --symbol XNAS:AAPL --currency USD`). Les deux fichiers,
uniquement dans les ressources de test, ne figurent pas dans l’APK de
l’application et ne requièrent pas de réseau en CI.

Le test compare les deux imports et la clôture brute à 430,47 USD,
vérifie l’identité de marché, et refuse d’en déduire une stratégie
courante, une observation actuelle de seuil ou un backtest ajusté.
Aucune position réelle n’est écrite. Ce test n’est ni une cotation,
ni un nouveau fournisseur, ni un essai du sélecteur système ou d’un
téléphone physique.
