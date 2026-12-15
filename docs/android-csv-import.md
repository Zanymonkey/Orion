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
séparateur virgule ou point-virgule ; guillemets doubles autour des champs autour des champs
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
