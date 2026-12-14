# Import privé de cours quotidiens

Le convertisseur prépare un export **OHLC quotidien pour un seul titre**, obtenu
auprès d’un fournisseur qui autorise son usage. Il ne contacte aucun service et
n’embarque ni clé ni cours. Garder les fichiers d’entrée et de sortie hors du
dépôt public. Les exports de transactions intrajournalières, les cours seuls et
les fichiers multi-titres ne conviennent pas à ce format.

1. Préparer un CSV UTF‑8 avec exactement les colonnes en ordre
   date,open,high,low,close, des dates AAAA-MM-JJ et des points décimaux.
   Le point-virgule est accepté avec --delimiter ';'.
2. Convertir localement (exemple fictif, chemins à remplacer) :

       python3 import_ohlc_csv.py --symbol XPAR:TEST --currency EUR \
         --source "Fournisseur et type d’export" \
         < ~/Téléchargements/cours.csv > ~/Téléchargements/orion-cours.json

   Par défaut, les prix sont marqués **non ajustés**. N’ajouter --adjusted
   que lorsque le fournisseur documente l’ajustement des quatre prix OHLC.
   Le programme ne vérifie pas les droits du fournisseur ou l’identité du titre.
3. Copier le JSON en privé sur l’appareil, puis ouvrir **Analyser un historique
   de cours** dans l’application Android et sélectionner le fichier. Si la
   conversion échoue, ne pas importer le fichier de sortie. L’application
   conserve ses seuils distincts pour le calcul de signaux et le backtest.

**Piste Euronext :** les [transactions différées MiFID](https://marketdata.euronext.com/data-reporting-service/trades-file)
sont accessibles gratuitement selon les conditions propres à ce service. Ce sont
des transactions récentes, pas un historique OHLC quotidien ajusté ; ne pas
les alimenter directement dans ce convertisseur. Ne pas redistribuer sans
vérifier les conditions applicables. Aucun flux de cotations automatique ni
couverture mondiale n’est fourni par cet outil.
