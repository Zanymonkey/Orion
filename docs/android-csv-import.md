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
