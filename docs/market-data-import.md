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
         --output ~/Téléchargements/orion-cours.json < ~/Téléchargements/cours.csv

   Par défaut, `adjusted: false` signifie que la base n’est pas confirmée.
   Ajouter `--adjusted` uniquement si le fournisseur documente l’ajustement
   des quatre prix OHLC (analyse et backtest). Ajouter `--raw` uniquement si
   le fournisseur documente une clôture brute non ajustée : le JSON contient
   alors `adjusted: false` et `price_basis: "raw"`, exigés par Android pour
   associer une clôture importée à une position. Les deux options sont
   incompatibles. Les anciens JSON sans base explicite restent consultables,
   mais ne doivent pas être relabellisés sans vérifier le fournisseur.
   Le programme ne certifie ni la base des prix, ni les droits du fournisseur,
   ni l’identité du titre. Vérifier également la devise et les opérations sur
   titres avant toute comparaison. Ce parcours n’active aucune alerte automatique.
   `--output` préserve le dernier fichier valide en cas d’erreur et refuse
   les destinations dans un dépôt Git ; la redirection de stdout ne le garantit pas.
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

## Reprise du 15 décembre 2026

PR 35 déjà fusionnée : `1156cf26d6ad7afd8d2bbd22d85a1e16e1b23b34` ; [CI Android principale 49479502312](https://github.com/Zanymonkey/Orion/actions/runs/49479502312) verte (API 26/35, signature de répétition et continuité). Aucun PR ouvert au contrôle initial. Le convertisseur privé est aligné sur le nouveau contrat de base de prix ; 13 tests Python locaux réussis (3 nouveaux), données synthétiques. CI Python du candidat à vérifier avant fusion. Aucun fichier réel, téléphone, signature permanente ou fournisseur testé ou ajouté. Pas de nouvel horaire, permission, dépendance ou artefact. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; quota de stockage du compte non accessible. Reprise : vérifier le SHA et la CI du candidat, puis compléter le test de partage explicite dans le widget et le parcours de données autorisées, sans activer de notification automatique sur clôture TWSE brute.
