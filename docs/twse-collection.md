# Collecte privée des cotations quotidiennes TWSE

      python3 collect_twse.py --archive-dir "$HOME/orion-archives-twse"

Lancer depuis une machine autorisée disposant de Python 3.9+ et de la base
de fuseaux IANA (Europe ou Taïwan, le script utilise l’heure de Taipei).
Le script récupère sans clé la réponse CSV du [jeu 11549](https://data.gov.tw/en/datasets/11549).
Il ne publie rien et refuse un dossier situé dans un dépôt Git.
Une exécution effectue au plus une requête, refuse les redirections et ne
fait jamais de repli vers une autre URL. Tout échec laisse les archives antérieures en place.
Le workflow GitHub **TWSE clôtures — collecte de contrôle** effectue au plus
un téléchargement planifié par jour ouvré vers 15 h 37 à Taipei
(07 h 37 UTC). Il utilise un runner GitHub standard d’un dépôt public,
sans secret, sans permission d’écriture ni stockage d’artefact.
Il exécute les tests, valide une séance dans le dossier temporaire du
runner et ne conserve dans les logs que les compteurs, la date et
l’empreinte. Ce contrôle automatisé ne constitue pas un historique.
Pour conserver les séances, utiliser l’archive privée sur une machine
autorisée dotée d’un répertoire persistant. Les jours fériés ou en cas de
retard, garder la date de la dernière séance publiée et ne jamais la
présenter comme une séance du jour.

Le champ de journal `session_status` compare la séance reçue au calendrier
prévisionnel de Taipei, sans requête supplémentaire. La période officielle
prise en charge va du 24 décembre 2026 au 31 décembre 2027. Une fermeture
prévue avec la dernière séance attendue est distincte d’une séance antérieure
un jour de cotation prévu. Hors période, une séance antérieure est signalée
sans conclure à un retard. Les fermetures imprévues et la publication réelle
ne sont pas prédites. Les anomalies sont visibles sans écraser les archives
ni changer le calendrier de lancement.
Source : Taiwan Stock Exchange / FSC, [jeu 11761](https://data.gov.tw/en/datasets/11761)
et [avis 1150207467](https://wwwc.twse.com.tw/IIH2/en/announce/), dates
converties en ISO ; Open Government Data License v1.0 pour le jeu 11761.

**Attribution :** Taiwan Stock Exchange (TWSE) ; Securities and Futures Bureau,
Financial Supervisory Commission, Taiwan ; Daily Trading Information of Listed
Stocks, jeu 11549, lancé en 2017 (aucun numéro de version des données indiqué).
Le jeu est fourni sous [Open Government Data License, version 1.0](https://data.gov.tw/license).
La normalisation ORION convertit les dates ROC en ISO et conserve les seuls prix
d’ouverture, plus haut, plus bas et clôture en TWD, non ajustés, pour le
pilote vérifié `XTAI:2330` (TSMC). Le CSV ne contient pas de devise et
certains [ETF de la TWSE](https://www.twse.com.tw/downloads/zh/ETF/ETFcode.pdf#page=4)
sont libellés en devises étrangères. Les autres codes sont exclus et comptés
séparément sans essayer de déduire leur devise. Ne pas utiliser les anciennes
archives `twse-AAAA-MM-JJ.json` pour valoriser des positions : leur étiquette
TWD n’était pas vérifiée. L’export
`twse-v3-AAAA-MM-JJ.json` ne remplace ni ces fichiers ni les exports v2.
Il ajoute `comparison_hint`, dérivé de la colonne de variation : nombre
sans marqueur (`unflagged_numeric`), non comparé (`not_compared`) ou
inconnu (`unknown`). Ce champ n’atteste pas l’absence d’opération sur
titres. Le prix et l’empreinte du CSV restent distincts.
L’archive indique la date de séance, la provenance, la licence, le SHA-256
du CSV d’origine et le nombre de lignes sans cotation. Le CSV brut n’est
pas stocké. Pas de temps réel, pas de rétropolation
ni de reconstitution de séances historiques, et pas de connexion Android dans
ce premier lot. Les cours ne sont pas adaptés aux signaux qui exigent des
prix ajustés. Une correction de la source ne remplace jamais silencieusement
un fichier déjà archivé.

## Export historique privé vers Android (candidat, 15 décembre 2026)

Avec 15 à 2 000 archives v3 déjà conservées en privé :

    python3 export_twse_history.py --archive-dir "$HOME/orion-archives-twse" --output "$HOME/orion-twse-history.json"

Transférer le JSON localement, ouvrir **Analyser un historique de cours** sur
Android et importer le fichier. Le convertisseur ne contacte aucun service,
refuse les archives invalides et conserve l'export précédent en cas d'erreur.
Seul XTAI:2330 / TWD est admis. Il trie les séances réelles disponibles sans
combler les lacunes ; les anciennes archives v1/v2 ne sont pas utilisées.
Les empreintes des CSV d'origine et les marqueurs de comparaison sont conservés
dans le JSON, mais Android n'affiche pas ces métadonnées par séance ; les CSV
ne sont pas disponibles pour vérifier leurs empreintes. L'identité et la
provenance déclarées ne constituent donc pas une authentification des fichiers.
L'export déclare adjusted: false sans price_basis : lecture/analyse descriptive
uniquement, aucun backtest ajusté, partage de stratégie ni association aux
positions. Ne pas requalifier le fichier en raw pour contourner ces protections.
La couverture des opérations sur titres et l'autosurveillance restent bloquées.
Le catalogue officiel du jeu 11549 (voir ci-dessus) confirme accès gratuit et
licence ouverte v1.0 au 15 décembre 2026. Aucune donnée tierce n'est publiée.

Reprise sur main c38a8662989630b0e707d424067ede3a92680892 : PR 44 et 45 déjà
fusionnées, CI Android 49550650939 et 49551865367 réussies (API 26/35,
signature de répétition et continuité). Aucun PR ouvert au contrôle.
Sept tests locaux du convertisseur réussis avec archives synthétiques et copie
de la fonction d'écriture privée existante ; CI Python complète et essai réel
d'import Android restent à vérifier. Pas de nouvelle requête, fréquence,
permission, dépendance ou artefact. Runners publics standard gratuits ;
119 artefacts actifs du dépôt, environ 13,06 Mo ; quota du compte inaccessible.
Suite : vérifier le SHA et la CI du candidat, tester le JSON sur Android, puis
élargir les sources autorisées. Signature permanente et essai physique restent
à réaliser ; ne pas activer les alertes automatiques TWSE brutes.

### Test transversal Android et disponibilité du stock d’archives

La CI Android existante construit 15 fichiers v3 **synthétiques** dans
un dossier temporaire hors Git. Elle exécute la commande Python
d’export sans transformation de sa sortie, puis importe ce JSON
dans l’activité Android via les ressources de test. L’identifiant,
la devise, les dates et une lacune volontaire sont vérifiés. Le
portefeuille et la stratégie ajustée doivent rester inaccessibles
depuis cet import. Le fichier synthétique ne fait pas partie de
l’APK de l’application et n’est pas publié comme données de marché.

La tâche GitHub 07:37 UTC écrit sur un runner temporaire et ne
conserve pas ses sorties. Sa réussite ne construit donc pas une
archive privée. Sans archives antérieures, avec un stockage durable
à partir du 14 décembre inclus et aucune séance manquée, 13 séances
au plus sont disponibles au 31 décembre (pause du 25 décembre), et
la quinzième le 5 janvier 2027 au plus tôt, après la fermeture du
1er janvier. Ce parcours historique n’est pas un prérequis à la V1.
L’archive AAPL réelle autorisée et l’exercice TWSE synthétique
valident deux choses différentes ; ni l’un ni l’autre n’est un flux
boursier temps réel.


Le test transversal de la PR 47 est confirmé sur main
[`0794533`](https://github.com/Zanymonkey/Orion/commit/07945333453d69c7334b36ab0743824934178d48) :
[CI Android 49564261243](https://github.com/Zanymonkey/Orion/actions/runs/49564261243)
réussie sur API 26 et 35. Archives synthétiques uniquement, pas de
stock historique réel durable. Pour la sortie privée, choisir un fichier
direct, non un lien symbolique ; voir [protection de la destination](market-data-import.md).


## 17 décembre — archivage privé Hon Hai sur sélection explicite (candidat)

Le même collecteur accepte désormais une sélection explicite de la cotation locale 2317, en TWD, déjà vérifiée dans [twse-quotes.md](twse-quotes.md). Le mode par défaut reste 2330, avec les mêmes fichiers v3 et le même contenu. Pour Hon Hai :

    python3 collect_twse.py --code 2317 --archive-dir "$HOME/orion-archives-twse"
    python3 export_twse_history.py --code 2317 --archive-dir "$HOME/orion-archives-twse" --output "$HOME/orion-hon-hai-history.json"

Une commande de collecte sélectionne un seul code, effectue au plus une requête et ne substitue jamais l’autre cotation. Les archives 2317 sont nommées twse-2317-v3-AAAA-MM-JJ.json ; celles de 2330 restent twse-v3-AAAA-MM-JJ.json. Elles peuvent cohabiter sans écrasement ni mélange. Le compteur historique unverified_currency compte les codes exclus du pilote sélectionné, pas une mesure de toutes les devises de la bourse. Le convertisseur exige 15 à 2 000 séances du titre sélectionné, la devise et la provenance existantes, et refuse un fichier mal étiqueté. Importer le JSON dans l’analyse Android de XTAI:2317 / TWD. Comme pour 2330, adjusted reste false et price_basis est absent : historique descriptif uniquement, sans association aux positions ni stratégie ajustée ni alerte automatique. Aucun rattrapage des séances manquantes, aucune archive réelle préexistante supposée. La tâche de contrôle GitHub continue de sélectionner 2330 ; aucun nouvel horaire ni appel supplémentaire par exécution. Le catalogue https://data.gov.tw/en/datasets/11549 confirme gratuité et licence Open Government Data v1.0 ; aucun cours publié. Ne pas augmenter la fréquence de téléchargement pour constituer les deux séries.


Le candidat de test transversal Hon Hai utilise le même exporteur CLI dans la CI Android, avec 15 séances entièrement synthétiques, puis vérifie la lecture sur les deux API Android, le rejet d'un fichier TSMC pour une sélection Hon Hai et le retour à l'affichage descriptif après import correct. Pas de deuxième parcours DocumentsUI revendiqué : le flux Hon Hai est injecté au point de lecture habituel, tandis que le parcours DocumentsUI TSMC reste couvert. Validation CI requise ; pas de données réelles ni de modification du comportement de production.


### 17 décembre — collecte privée groupée (candidat)

Pour collecter les deux pilotes en une seule requête autorisée, à la place des deux commandes individuelles :

    python3 collect_twse.py --all-pilots --archive-dir "$HOME/orion-archives-twse"

Chaque archive conserve le format v3 et le nom de fichier existants ; les deux empreintes du CSV sont identiques si les deux réussissent. Un titre absent, invalide ou en conflit ne supprime pas le résultat valide de l'autre. Une réponse globalement invalide (date mixte, doublon, en-tête) refuse les deux. Le bilan JSON indique `ok`, `partial` ou `refused`, avec code, état et provenance par pilote valide ; code de sortie 2 si au moins un pilote est refusé. Une panne de transport utilise le refus CLI existant. Pas de transaction globale sur les deux archives : une interruption peut laisser une seule archive valide. Une nouvelle exécution à l'occasion de la prochaine collecte autorisée conserve les archives identiques et refuse les conflits ; pas de nouvelle tentative automatique. Ne pas cumuler cette commande avec les commandes individuelles. `--code` et `--all-pilots` sont exclusifs ; mode par défaut et tâche GitHub 2330 inchangés. Aucun historique réel ni fichier privé publié ; données brutes descriptives uniquement, aucune alerte automatique.

Correction de compatibilité Python 3.12 : la valeur 2330 par défaut est appliquée après validation des arguments, jamais dans le groupe exclusif. Les deux options explicites sont donc refusées avant toute requête, quel que soit leur ordre ; le mode individuel sans option conserve 2330. Vérification CI du candidat requise.

### 17 décembre — contrôle hébergé des deux pilotes (candidat)

Après fusion de la PR 105, la tâche existante doit exercer le mode groupé
sur une réponse réelle plutôt que contrôler uniquement 2330. Une seule
requête par exécution, même horaire, timeout, runner et permission en
lecture seule ; aucun artefact. Le JSON du journal contient désormais
`status` et `pilots` : chaque pilote valide indique seulement le code,
l'état d'archivage, la date, l'âge, la classe calendaire et le SHA-256 du CSV.
Aucun prix ni ligne CSV dans ce bilan. Si un pilote est refusé, l'autre
reste contrôlé et le job se termine en échec explicite (code 2), sans
nouvelle tentative automatique. Le test synthétique verrouille les champs
du rapport et les trois issues `ok`, `partial`, `refused`, avec une requête
simulée unique. La commande locale sans option reste 2330.
La réussite CI du SHA candidat est requise avant fusion ; même après
validation réelle, le runner temporaire ne constitue pas un historique
durable. Aucune qualification de prix ajusté ni alerte automatique.


### 17 décembre — cohérence de la période autorisée et du jour de Taipei (candidat)

Le [catalogue officiel en chinois](https://data.gov.tw/dataset/11549) confirme
(réponse TWSE du 17 septembre 2025) que le téléchargement automatisé du jeu
est autorisé et que les historiques antérieurs à mai 2017 ne sont pas inclus
dans cette licence. ORION applique la borne prudente du 23 mai 2017 (date de
publication du catalogue) aux deux pilotes, dès la lecture et avant l'écriture
d'une archive, ainsi qu'à l'export. Le format v3 et les archives existantes
valides restent inchangés. Le collecteur et l'exporteur utilisent désormais
le même jour civil de Taipei, notamment au changement de date à 16 h UTC.
Ce contrôle n'autorise aucun autre jeu ni une récupération historique externe.
Les fichiers déjà archivés hors période ne sont ni effacés ni exportés.
Tests synthétiques de frontière, dates malformées, changement de jour et
routage CLI ; validation du SHA candidat en CI avant fusion. Pas de prix
publié, nouvelle requête, fréquence, permission ou dépendance. Les alertes
sur clôtures brutes restent interdites.


## Fusion privée des historiques exportés (candidat, 17 décembre 2026)

Sur Mac, Windows (Python 3.9+ et fuseaux IANA disponibles) ou Linux, copier
volontairement les JSON Android et/ou Python dans un dossier privé hors Git.
Exemple, avec deux exports de la même cotation :

    python3 merge_twse_history.py --code 2330 --input /chemin/prive/a.json --input /chemin/prive/b.json --output /chemin/prive/fusion.json

Sous Windows utiliser des chemins locaux entre guillemets. Choisir 2317 pour
Hon Hai ; ne jamais mélanger les deux titres. Le programme vérifie le contrat
descriptif exact, la devise, les dates de Taipei, les OHLC et les marqueurs.
Deux à seize fichiers, chacun de 15 à 2 000 séances et au plus 5 Mo ; maximum
2 000 séances distinctes en sortie, sans suppression silencieuse. Les séances
identiques sont dédupliquées, les conflits de prix, de marqueur ou d'empreinte
refusent toute la fusion. Les lacunes restent visibles. Le fichier résultat
peut être importé dans l'analyse du titre correspondant sur Android.
Aucune fusion automatique, aucune écriture du tampon Android ou des positions.
Le résultat ne constitue ni un historique ajusté, ni une authentification des
empreintes, ni une autorisation de signaux automatiques. Ne pas publier ces
fichiers ; utiliser une destination privée distincte des entrées. L'écriture
est atomique sur le système de fichiers local ; aucun prix ou chemin privé
n'est affiché par le programme. Tests synthétiques dans la CI Python existante.


### Compléter un historique Android avec un petit stock de séances v3 (candidat)

    python3 merge_twse_history.py --code 2330 --input /chemin/prive/android.json --archive-dir /chemin/prive/archives --output /chemin/prive/fusion.json

Le dossier peut contenir de 1 à 2 000 séances valides pour le pilote sélectionné.
Il compte comme une des deux à seize sources ; au moins un historique JSON
complet est toujours nécessaire. Le seuil de 15 séances reste obligatoire pour
l'export autonome, les entrées JSON et le résultat importable sur Android.
La sortie doit rester hors du dossier des archives et distincte des entrées.
Conflits, lacunes, dates, précision des nombres et provenance sont contrôlés
sans requête supplémentaire. Aucun ajustement, signal automatique, portefeuille
ou publication de cours. Tests synthétiques, CI exacte requise avant fusion.


### Contrôle des chemins privés et couverture CI (candidat)

Utiliser un dossier d’archives réel, hors de tout dépôt Git et hors du dossier du code ORION, même si ce dernier provient d’un ZIP sans `.git`. Un lien symbolique direct vers un dossier d’archives est refusé ; choisir son chemin réel. La CI Python existante doit se déclencher également lorsque le fusionneur, le collecteur, le calendrier TWSE ou leurs tests changent. Aucun nouvel horaire ou droit ; tests synthétiques uniquement, CI exacte requise avant fusion.


### 17 décembre — validation avant téléchargement (candidat)

Le collecteur applique désormais les protections du dossier privé avant toute requête, en mode individuel comme groupé, puis à nouveau avant chaque écriture. Un dossier dans le code ORION même sans `.git`, un marqueur Git dans les ancêtres, un lien symbolique direct ou un chemin traversant un fichier sont refusés. Un fichier d’archive existant non régulier est refusé sans lecture. Les anciens fichiers restent intacts ; aucun changement de format, de source, de fréquence ni de signal. Ce contrôle n’est pas une protection contre un processus hostile qui modifierait simultanément les chemins locaux : utiliser un dossier privé sous son contrôle. Tests synthétiques et CI exacte requise.


### 17 décembre — disponibilité du stock privé sur ordinateur (candidat)

Sur Mac, Windows ou Linux, vérifier les deux titres avant un export :

    python3 export_twse_history.py --archive-dir "$HOME/orion-archives-twse" --inspect

Sous Windows, remplacer le chemin par celui du dossier privé. Ajouter
`--code 2317` ou `--code 2330` pour limiter le contrôle à un titre. Le bilan
JSON local indique le nombre de séances v3 valides, la première et la dernière
date, et le nombre manquant pour atteindre 15. `empty` et `insufficient`
sont des états normaux ; `ready` indique uniquement que le seuil d'export
descriptif est atteint, sans garantir la continuité, la fraîcheur ni la
couverture des opérations sur titres. `refused` indique une archive ou
destination invalide, sans afficher de prix ou chemin privé ; code de sortie
2 si un pilote est refusé. L'autre pilote reste contrôlé. Aucun fichier
écrit, aucune requête réseau. `--inspect` et `--output` sont exclusifs.
La commande d'export existante conserve le pilote 2330 par défaut et le
minimum de 15 séances ; les alertes automatiques restent désactivées.
Tests synthétiques et CI exacte requise.


## Collecte combinée (18 décembre, candidat)

Sur Mac/Windows/Linux, `python3 asset_registry.py --twse --output /chemin/prive/registry.json --archive-dir /chemin/prive/seances` (Windows : utiliser `python` et deux chemins privés distincts) effectue une seule requête officielle pour le registre de recherche et les deux pilotes historiques. Importer le registre JSON dans la recherche Android/PWA ; utiliser ensuite `export_twse_history.py` après 15 séances pour chaque pilote. Les identités ne certifient ni les devises ni les cours des autres instruments. Les trois résultats sont indépendants : code de sortie 2 si une partie échoue, les sorties valides restent disponibles, un conflit d'archive n'écrase rien. Le registre est remplacé atomiquement en cas de succès. Le rapport console ne contient que des métadonnées (nombre, statut, date, empreinte), aucun nom ou cours. Le contrôle CI TWSE existant utilise des fichiers temporaires, sans publication, sans ajout de tâche planifiée ni d'appel réseau par exécution. La collecte durable reste locale et volontaire ; ne pas activer les alertes sur les clôtures brutes.


### 18 décembre — protection de la séance du registre privé (candidat)

Le registre TWSE existant ne peut plus être remplacé par une séance antérieure ni par un CSV différent pour la même séance lorsque sa provenance ORION 11549 est reconnue. Une correction officielle peut être enregistrée dans un autre fichier privé et comparée avant remplacement volontaire. Un rejeu identique et une séance plus récente restent acceptés. En collecte combinée, le refus du registre n'empêche pas l'archivage indépendant des deux pilotes. Le contrôle ne certifie pas l'authenticité du fichier existant et ne protège pas contre une modification concurrente hostile ; la provenance non TWSE et les fichiers non JSON gardent le comportement de remplacement explicite antérieur. Aucun nouveau téléchargement, prix, signal ni horaire. Tests synthétiques ajoutés ; CI Python exacte requise.


### 18 décembre — santé du registre dans la collecte combinée (candidat)

Le rapport JSON de `asset_registry.py --twse --output ... --archive-dir ...` indique aussi, pour le registre effectivement écrit, la séance ISO, son âge civil à Taipei, la classe du calendrier planifié et le SHA-256 du CSV. Ces champs sont identiques à ceux des pilotes valides issus du même téléchargement. `ok` signifie que les trois écritures ont réussi (ou archives identiques), pas que la source est fraîche. Une ancienne séance peut être la dernière séance planifiée lors d'une fermeture ; un calendrier hors couverture est explicitement inconnu. Ne pas traiter ces métadonnées comme une preuve de cotation en temps réel, de devise ou de comparabilité. Les registres JSON préexistants à clés dupliquées ou à imbrication excessive sont refusés sans écrasement ; les deux pilotes restent indépendants. Choisir un autre nom privé pour examiner un registre refusé. Les formats du registre importable et des archives, la commande d'export simple, les horaires et les permissions sont inchangés. Aucun prix ou nom d'instrument dans le bilan. Tests synthétiques ; CI exacte requise avant fusion.


### 18 décembre — historique privé MediaTek (candidat)

Le code exact `2454` (MediaTek, XTAI, action locale) est admis en TWD pour les historiques descriptifs. Identification : https://www.mediatek.com/investor-relations/investor-relations-faq et https://www.twse.com.tw/IIH2/en/company/stock.html?code=2454 ; devise de négociation corroborée le 18 décembre par https://www.marketscreener.com/quote/stock/MEDIATEK-INC-6495333/quotes/ (identité/devise uniquement, aucune donnée de ce site importée). Les seuls cours collectés restent ceux du jeu ouvert 11549. Aucun élargissement à un code inconnu ou ETF.

Sur Mac/Windows/Linux, employer les commandes existantes avec `--code 2454` : `python3 collect_twse.py --archive-dir /chemin/prive/archives --code 2454`, puis `python3 export_twse_history.py --archive-dir /chemin/prive/archives --inspect --code 2454` et, après au moins 15 séances, `python3 export_twse_history.py --archive-dir /chemin/prive/archives --output /chemin/prive/mediatek.json --code 2454`. Adapter les chemins et la commande Python à Windows. Import JSON local dans l'écran Analyse Android, en sélectionnant XTAI:2454 ou en import libre. L'archive est non ajustée, sans base de prix certifiée, donc descriptive uniquement, pas de signal ni de position associable. Le flux automatique et les deux pilotes de cotation directe restent inchangés ; pas de troisième collecte automatique, ni de widget ou notification dédié. Pas de garantie de continuité des séances. Tests synthétiques et CI Android/Python exactes requises.
