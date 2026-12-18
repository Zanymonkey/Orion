# Import privé de cours quotidiens

Le convertisseur prépare un export **OHLC quotidien pour un seul titre**, obtenu
auprès d’un fournisseur qui autorise son usage. Il ne contacte aucun service et
n’embarque ni clé ni cours. Garder les fichiers d’entrée et de sortie hors du
dépôt public. Les exports de transactions intrajournalières, les cours seuls et
les fichiers multi-titres ne conviennent pas à ce format.

1. Préparer un CSV UTF‑8 avec les colonnes en ordre
   date,open,high,low,close, et éventuellement une sixième colonne volume.
   Le volume (même vide) est ignoré et n’est ni validé ni exporté ; aucun
   indicateur de volume n’est calculé. Les autres colonnes sont refusées.
   Utiliser des dates AAAA-MM-JJ et des points décimaux. Le point-virgule
   est accepté avec --delimiter ';'. La date maximale est celle du jour UTC,
   comme dans l’import Android ; cela ne certifie pas la clôture de la séance.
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

## Reprise du 15 décembre — OHLCV privé

PR 39 fusionnée ; CI candidate [49512916368](https://github.com/Zanymonkey/Orion/actions/runs/49512916368) et CI Android [49518307928](https://github.com/Zanymonkey/Orion/actions/runs/49518307928) sur `4eb9e571d4f976cf0bcdcb260d9977f45f10cf59` réussies (API 26/35, signature de répétition et continuité). Reprise sur main `1b481c6ae7c22582e57911fb82b1c511a3e57de0`, dont le changement supplémentaire ne concerne que les alertes publiques. Aucun PR ouvert au contrôle. Le convertisseur accepte désormais les exports quotidiens OHLCV à colonnes strictes, conserve exactement le contrat JSON et utilise UTC comme Android. 17 tests Python ciblés locaux réussis, dont quatre nouveaux ; données synthétiques, aucune source ou donnée réelle ajoutée, aucun téléphone physique ni clé permanente. Les empreintes Git des deux fichiers testés sont `347cb3d6c92008c33bebe3c5d8920c45fe224c7a` et `22f66e3f1382f414b26bd857fa2f8040ca3d348e`. CI complète du candidat à vérifier avant fusion. Aucun nouvel horaire, dépendance, permission ou artefact ; runners standard publics gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; quota global du compte inaccessible. Suite : intégration d’un historique réellement autorisé dans le parcours Android, provenance et opérations sur titres ; distribution avec clé stable privée et essai physique restent à faire. Ne pas activer les alertes automatiques de position à partir de clôtures TWSE brutes.


## Protection de la destination privée — 15 décembre 2026

Les commandes CSV et TWSE refusent un lien symbolique en guise de fichier de
sortie (même un lien cassé), ainsi qu'une destination non régulière.
Le fichier temporaire est vidé et synchronisé avant le remplacement ;
un échec de synchronisation laisse le dernier export valide intact.
Utiliser un dossier privé existant, non partagé, et un nom de fichier direct.
Le contrôle n'est pas une défense contre un autre processus modifiant
simultanément l'arborescence ; il ne constitue pas non plus une garantie
de persistance du répertoire lors d'une coupure électrique.

Reprise sur main `07945333453d69c7334b36ab0743824934178d48` : PR 46 et 47 intégrées ;
[CI Python 49556688577](https://github.com/Zanymonkey/Orion/actions/runs/49556688577)
et [CI Android 49564261243](https://github.com/Zanymonkey/Orion/actions/runs/49564261243)
réussies. L'export TWSE synthétique est désormais testé jusqu'à l'activité
Android, API 26/35, sans accès aux positions ni aux stratégies ajustées.
Six contrôles locaux réussis sur une copie de la fonction d'écriture
privée modifiée (liens, répertoire, échecs de synchronisation et de
remplacement, lien vers Git, écriture normale). Les tests complets et le
parcours CLI TWSE du candidat restent à vérifier en CI avant fusion.
Aucun historique réel ajouté, pas de nouvel horaire, permission,
dépendance ou fournisseur. Runners publics standard gratuits selon
https://docs.github.com/en/actions/concepts/billing-and-usage ;
quota global de stockage du compte non accessible.
Suite : contrôler les CI du SHA candidat, poursuivre les données
autorisées et la distribution Android ; clé privée stable et téléphone
physique non accessibles. Ne pas activer les alertes automatiques TWSE.

## 16 décembre — syntaxe numérique portable des cours OHLC

Le convertisseur Python applique désormais aux quatre prix la syntaxe
décimale ASCII déjà utilisée par l'import CSV Android : chiffres, point
suivi de chiffres facultatif, exposant e/E facultatif (signe permis
dans l'exposant), au maximum 40 caractères après retrait des espaces
extérieurs. Les prix positifs finis et la cohérence OHLC restent obligatoires.
Les formats auparavant acceptés seulement par Python (p. ex. +10, 10.,
chiffres non ASCII, séparateurs de milliers par soulignement) sont refusés.
Corriger explicitement le format auprès du fournisseur plutôt que deviner
une valeur. Ce contrôle ne constitue pas une parité complète des parseurs
CSV (guillemets, espaces Unicode et limites des lignes notamment), ni une
certification de la devise, de la séance ou de la base des prix.

Reprise sur main `3e96305bb6e16ffcfd7f5113b5c042aa08b7c56f` : PR 71 et 72
fusionnées, [CI PR 71](https://github.com/Zanymonkey/Orion/actions/runs/49722350603)
et [CI PR 72](https://github.com/Zanymonkey/Orion/actions/runs/49728437680)
vertes. [CI main](https://github.com/Zanymonkey/Orion/actions/runs/49729370133)
en cours au contrôle, sans relance. Aucun PR ouvert.
Quatre tests Python ciblés (20 sous-cas), neuf échecs reproduits avant
correction. Empreintes Git des deux fichiers testés :
`b1e06659f1ffcbe1c60f77d33d314abf7820fd25` et
`8b7c35d65e099656ddf772095a09ded06ace9f8a`.
CI Python complète requise avant fusion. Pas de nouvel horaire,
permission, dépendance, fournisseur, licence de données ou rétention.
176 artefacts actifs, 21 233 784 octets au contrôle ; quota global
du compte inaccessible. Runners publics standard gratuits selon
https://docs.github.com/en/actions/concepts/billing-and-usage.
Aucun téléphone physique, certificat permanent ou nouveau cours réel
testé. Prochaine reprise : vérifier CI exacte du candidat et de main,
poursuivre les données autorisées et la distribution Android durable ;
ne pas activer les alertes automatiques TWSE sur clôtures brutes.

## 17 décembre — contrôle de devise avant conversion privée

Comme Android, le convertisseur refuse une devise autre que TWD pour les deux cotations vérifiées XTAI:2330 et XTAI:2317, quelle que soit la base de prix. La casse est ignorée uniquement pour ce contrôle, sans renommer le titre ni assimiler un ADR. Aucune conversion monétaire implicite. Les autres instruments restent soumis aux déclarations du fournisseur ; cette règle ne vérifie ni identité ni licence. Un refus ne remplace pas un export privé existant et ne produit aucun JSON sur stdout. Aucun cours ni alerte automatique ajouté.


### 18 décembre — import PWA et devise MediaTek (candidat)

Dans la PWA (Android, iPhone, Mac, Windows via navigateur), ouvrir Analyse puis Analyse technique locale et sélectionner un JSON privé autorisé. Entre 15 et 20 000 séances, 5 Mo maximum, UTF-8 strict ; dates civiles ISO jusqu'au jour UTC, ordre strict, OHLC numériques positifs cohérents. Les indicateurs sans assez de séances sont affichés indisponibles. Le seuil de 60 séances et la fraîcheur glissante de 168 heures depuis minuit UTC de la dernière séance pour le candidat expérimental restent inchangés. Les trois identités locales TWSE 2330, 2317, 2454 exigent TWD dans le convertisseur CSV et la PWA ; aucune devise n'est inférée pour les autres instruments. L'export TWSE 11549 impose ses métadonnées et empreintes déclarées, sans les authentifier ; il reste descriptif, sans plan, position, alerte ou backtest. Une base contradictoire est refusée ; une base explicite inconnue ne donne pas de plan. Aucun stockage du fichier, réseau ou permission ajouté. La PWA n'est pas une application native ni un widget système. Tests JS synthétiques et export Python synthétique dans la CI existante ; aucun essai physique.


### 18 décembre — backtest local PWA (candidat)

Après import d'un historique autorisé dans Analyse, bouton de simulation locale pour 62 à 2 000 séances avec ajustement explicitement déclaré, hors archive TWSE brute. Au-delà de 2 000 séances les indicateurs restent disponibles ; aucun sous-échantillonnage implicite. Paramètres fixes reproductibles : 10 000 unités de la devise du fichier, risque brut 1 %, frais 0,1 % à chaque opération. Le rapport affiche fenêtre, rendement, référence achat-conservation, drawdown et état des transactions. Signal sur les seules séances antérieures, entrée à l'ouverture suivante, stop prioritaire en cas de double seuil. Le modèle reste mono-actif, sans spread, glissement, liquidité ou impôt ; aucun ordre, aucun stockage du fichier, aucun réseau. Un historique ancien reste admissible pour cette simulation rétrospective, pas pour un plan actuel. Ajustements et séances non certifiés. Parité synthétique avec backtest.py exigée en CI (six scénarios). Aucun navigateur ou téléphone physique testé. PWA uniquement, pas de nouveau widget système ni candidat de distribution.
