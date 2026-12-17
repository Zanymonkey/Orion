# Data policy
Public code is separate from personal data. Do not commit provider datasets unless redistribution is expressly permitted. Local registry import accepts JSON with assets containing name, ticker, market and optional isin/cik. Browser localStorage is not encrypted or synchronized. Import only authorized data. Automated private collection and authenticated cloud storage remain pending. SEC collector requires a declared contact and must be run privately. Nasdaq Trader and other providers require review of automated personal-use rights before integration. Existing public radar and alert exports require source-by-source review; no personal portfolio data may enter them.

## Private SEC registry export
`python3 asset_registry.py --output ~/orion-private/assets.json` requires a privately configured `SEC_CONTACT` environment variable containing a declared contact email. Do not put that value in GitHub variables, logs, command history or the repository. The exporter now requires a destination outside Git worktrees (including resolved symlinks), makes one bounded request, validates and deduplicates exact identities by CIK/name/ticker/market, and replaces the file atomically. Import the authorized JSON using the PWA local import; do not copy it into the public `data/` directory. This is a safeguard against accidental publication, not encryption or a guarantee of filesystem security. No automatic request or public export is enabled. SEC coverage is not worldwide; this does not add prices or guarantee current listings. Review the [SEC access guidance](https://www.sec.gov/search-filings/edgar-application-programming-interfaces) and [developer policy](https://www.sec.gov/about/developer-resources) before private use. No new redistribution rights are asserted.

14 December 2026: five deterministic Python tests passed locally using synthetic fixtures and mocked HTTP; no live SEC request, provider data, or contact was used. Run `python3 -m unittest test_asset_registry -v` to reproduce. Next: ensure CI runs for registry changes and validate the private import with authorized data without exposing any contact or dataset. Android development proceeds on separate branches.

Integration reprise le 14 décembre : le candidat `8204dbfc` a passé la [CI Python 49280953609](https://github.com/Zanymonkey/Orion/actions/runs/49280953609). Les fichiers du collecteur et des tests sont repris à l’identique sur la branche principale actualisée ; le déclencheur Python conserve les contrôles du radar et couvre aussi l’import CSV. La CI d’intégration doit réussir avant fusion. Aucun appel SEC réel ni nouvelle donnée dans le dépôt.

## Pilote : déclarations réglementaires TWSE (2330)

Le radar réutilise son horaire existant pour consulter le
[jeu 18415 — Daily Important Information of Listed Companies](https://data.gov.tw/en/datasets/18415),
Taiwan Stock Exchange / Securities and Futures Bureau (FSC), jeu publié en
2015, sous [Open Government Data License v1.0](https://data.gov.tw/en/license).
ORION sélectionne uniquement les avis du code 2330, convertit leurs dates
et heures de Taipei en UTC, génère un libellé neutre et déduplique à partir
du code, de l’heure et de la clause. Il ne copie ni les noms de personnes,
ni les sujets, ni les descriptions. Le lien renvoie au jeu officiel, pas
à une édition historique garantie. Le fichier est temporaire ; aucun CSV
ni liste d’intérêts privée n’est publiée. Une déclaration n’est ni une
alerte prioritaire, ni un signal. Une édition vide pour ce titre n’indique
pas qu’il n’y a jamais eu de déclaration.


## Protection du registre SEC privé (15 décembre 2026)

Les noms distincts pour un même CIK/ticker/marché ne sont plus supprimés
selon l'ordre des lignes du fournisseur : Android peut afficher les alias
et refuser l'analyse liée si la clé est ambiguë. Cela peut imposer une
correction manuelle du registre ; aucun MIC, prix ni cotation active n'est
déduit. L'export refuse les liens symboliques de destination et les fichiers
non réguliers avant la requête ; il revalide le chemin après collecte,
synchronise le fichier temporaire avant remplacement et conserve l'export
précédent si l'écriture ou le remplacement échoue. Il garde la création de
dossiers privés et les limites existantes. Ce n'est pas une défense contre
un adversaire modifiant simultanément le système de fichiers, ni un coffre
chiffré. Toujours conserver le contact et les données hors GitHub.

Reprise : PR 56 fusionnée, CI main [49627126906](https://github.com/Zanymonkey/Orion/actions/runs/49627126906) verte ; PR 57 fusionnée après [CI candidate 49631121098](https://github.com/Zanymonkey/Orion/actions/runs/49631121098) réussie. La sélection JSON positive via le sélecteur système est vérifiée sur API 35 uniquement, pas sur API 26 ni téléphone physique. CI main [49632373337](https://github.com/Zanymonkey/Orion/actions/runs/49632373337) en cours lors du contrôle, ne pas relancer. Base 1b8dad92d6ab775ea4e5eeef63652568e271b318. Onze tests locaux du registre réussis (quatre nouveaux), HTTP simulé, aucun contact réel. Blobs testés e0cc6edffb8a61b23710a35fdff1a42fb901aedd et bfb39c18b883872d0105de548008514bd7e4d0ea. CI Python exacte requise avant fusion. Pas de nouvelle source, permission, dépendance, horaire ni rétention. 148 artefacts actifs, 16 972 893 octets ; quota global inaccessible. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage. Vérifier ensuite les CI, poursuivre le sélecteur, la distribution durable et les données autorisées. Aucun signal automatique sur clôtures TWSE brutes. Ni clé permanente ni appareil physique accessibles.

## Pilote : couverture des déclarations TPEx OTC

Le même Radar lit une fois par exécution le
[jeu officiel 18418, Important daily information for OTC companies](https://data.gov.tw/en/datasets/18418)
du Securities and Futures Bureau, Financial Supervisory Commission (Taïwan),
publié en 2015. Ce jeu est mis à disposition gratuitement sous
[Open Government Data License v1.0](https://data.gov.tw/en/license) ;
sa réutilisation est soumise aux conditions de cette licence.
Le Radar web affiche uniquement le nombre de codes émetteurs distincts et
la date d’édition à Taipei : ni code individuel, ni nom, ni texte, ni CSV.
Ce chiffre ne mesure ni le nombre total de sociétés cotées ni le nombre de PME
et ne couvre pas toutes les catégories du TPEx. Ce n’est ni un cours, ni
une alerte, ni une source de signal ; la santé des flux de nouvelles
existants, l’APK et son widget ne changent pas.

Une réponse vide, mal formée, mixte, antidatée ou trop ancienne ne
remplace pas la dernière édition validée. En cas d’indisponibilité, la
ligne web conserve la date et le nombre précédents en les indiquant
comme historiques. Aucun nouvel horaire, compteur privé ni stockage des
réponses brutes.

## Diagnostic des sources du radar

Les états publics distinguent une réponse HTTP (code numérique si valide),
un échec de transport, un flux invalide ou trop grand et une source non
configurée. Ni URL issue d’une exception, ni message, en-tête ou corps de
réponse ne sont publiés. Les autres flux et la dernière collecte réussie
restent indépendants. Une erreur HTTP ne déclenche pas un second appel.

L’entrée **SEC filings** reste visible mais n’est pas interrogée par le
Radar tant qu’un client et un contact technique légitime ne sont pas
configurés conformément aux [règles d’accès EDGAR](https://www.sec.gov/search-filings/edgar-search-assistance/accessing-edgar-data#fair-access).
Aucun contact n’est ajouté ici. Cette décision ne déduit pas le code HTTP
ni la cause des erreurs antérieures, et ne modifie pas le registre SEC
privé, les tâches existantes, les alertes ni leur horaire.


## Continuité du jeu 18415 (17 décembre 2026, candidat)

La dernière édition TWSE validée reste enregistrée comme date historique en cas d'échec. Une édition antérieure ne rafraîchit pas la santé du flux et n'ajoute pas d'avis ; une correction de même édition et une édition plus récente restent admises. La date conservée ne signifie pas que le flux fonctionne actuellement : vérifier `ok` et `last_ok_at`. Une ancienne date absente ou invalide n'est pas reconstruite. Aucun changement de source, de licence, de contenu publié, de fréquence ni de signal automatique. Tests synthétiques uniquement.
