# Cotations TWSE de fin de séance (Android)

Dans ORION Android, choisir **Consulter une clôture TWSE (Taïwan)**, saisir un
`2330` (TSMC), `2317` (Hon Hai) ou `2454` (MediaTek), puis **Lire la dernière séance publiée**. L’écran
affiche l’ouverture, les plus haut et bas, la clôture en TWD et la date locale
de la séance. Un résultat vieux de plus de quatre jours calendaires est
signalé comme ancien ; ce seuil ne modélise pas les jours fériés.

Le CSV ne contient pas la devise. Seules les actions ordinaires locales
de TSMC (`2330`), Hon Hai (`2317`) et MediaTek (`2454`) sont affichées en TWD. Hon Hai et MediaTek sont
en consultation seule ; l’association au portefeuille et le secours
restent limités au pilote TSMC. Pour les autres codes, ORION indique
que la devise n’est pas vérifiée, sans requête réseau. Certains ETF sont
cotés en devises étrangères : voir le [guide des codes de la TWSE](https://www.twse.com.tw/downloads/zh/ETF/ETFcode.pdf#page=4).
Les suffixes ne permettent pas de déterminer à eux seuls la devise exacte.

Le téléchargement se fait directement et uniquement à la demande vers le
[CSV officiel référencé par le catalogue](https://www.twse.com.tw/exchangeReport/STOCK_DAY_ALL?response=open_data).
ORION ne transmet pas le code saisi, n’enregistre pas le fichier et n’ajoute
pas de copie de cotations au dépôt. L’écran indique le SHA-256 du CSV exact.
Le programme convertit les dates de l’ère ROC en dates grégoriennes et
sélectionne les quatre prix sans les ajuster.

**Attribution** : Taiwan Stock Exchange / Securities and Futures Bureau (FSC),
année de la séance affichée, [Daily Trading Information of Listed Stocks,
jeu nº 11549](https://data.gov.tw/en/datasets/11549). Les données sont
accessibles sous [Open Government Data License v1.0](https://data.gov.tw/en/license),
sous réserve du respect de ses conditions d’utilisation. Le catalogue
indique un accès gratuit.

Il ne s’agit pas d’un historique, de cours en temps réel, de signaux ou d’un
flux mondial. Ce volet ne déclenche ni backtest, ni alerte, ni valorisation
automatique du portefeuille.

## Association locale à une position

Après une lecture réussie et récente (0 à 4 jours calendaires), le bouton **Associer cette clôture à une position locale** ouvre une confirmation de la base de prix non ajustée, puis l’écran des positions `XTAI:2330 / TWD`. Vérifier que prix d’entrée, stop et objectif sont exprimés sur cette même base. Le prix exact, la date de séance, la source et le SHA-256 sont transmis localement ; aucune position n'est modifiée avant l'enregistrement explicite. Une clôture plus ancienne que celle déjà enregistrée est refusée. Le widget conserve son réglage privé par défaut et n'affiche aucun titre ni montant. Les observations et le widget écartent les clôtures TWSE de plus de quatre jours (jour local à Taipei, à la lecture comme dans les positions, le widget et la restauration). Les autres imports conservent leur fenêtre de sept jours. Aucun ordre, nouvelle permission, requête supplémentaire ou publication de données. Le contrôle automatisé utilise une cotation fictive, pas un prix réel de TSMC, et vérifie l’association et le widget sur émulateur après compilation. La surveillance automatique du portefeuille, la vérification sur téléphone et l’historique restent à faire.

## Source de secours (lecture seule)

Si le téléchargement principal expire ou renvoie certaines erreurs temporaires,
ORION peut lire une fois le [jeu TWSE/FSC 11548](https://data.gov.tw/en/datasets/11548)
(Open Government Data License v1.0, accès gratuit). Le second fichier fournit
seulement un cours de clôture publié ; ORION ignore la moyenne mensuelle,
affiche la date Taipei et l’empreinte SHA-256 du CSV, et refuse les clôtures
anciennes ou futures. Ce résultat ne peut alimenter ni position, ni seuil, ni
signal : il ne remplace pas un OHLC. Aucun repli n’est tenté après un refus
d’accès, une limitation de débit ou un en-tête Retry-After. Les deux fichiers
sont hébergés par la même bourse : il ne s’agit pas d’un fournisseur indépendant.

## Actualisation directe depuis les positions (candidat)

Sur une position XTAI:2330 / TWD déjà associée au jeu 11549, le bouton
**Actualiser cette clôture officielle TWSE** permet, après confirmation de
l’actualisation, de lire une fois le CSV principal et de mettre à jour
uniquement la clôture. Ce dialogue ne confirme pas la base de la nouvelle
séance. Les quantités, prix d'entrée et seuils sont préservés.
Une séance identique, ancienne, future ou une modification concurrente de la
position est refusée ; la suppression ne recrée pas la position. Une panne
conserve la clôture existante. Le secours 11548 reste en lecture seule.
Le widget réaffiche les observations locales selon son consentement existant.
Aucune donnée privée n'est envoyée, aucun abonnement, aucune permission ni
nouvelle tâche périodique. Les requêtes utilisent les limites de taille et
délais existants, sans nouvelle tentative ni contournement de limitation.
12 contrôles Java de politique exécutés localement ; tests instrumentés
supplémentaires ajoutés à la CI API 26/35, à confirmer. Prochaine étape :
opt-in distinct et révocable pour actualisation automatique, avec gestion
des opérations sur titres, limitation des requêtes et notification locale.

## Confirmation privée de la base des seuils

Sur une position 2330/TWD avec une clôture officielle récente, **Confirmer la
base des seuils TWSE** enregistre dans la position le jour de séance auquel
le prix d’entrée, le stop et l’objectif ont été vérifiés. Une position
existante ou restaurée depuis une ancienne sauvegarde n’est pas confirmée
d’office. Modifier les prix ou remplacer la cotation par un import efface la
confirmation. Une clôture plus récente conserve l’ancienne date à titre de
trace mais ne l’utilise pas pour le P/L ni les seuils de la nouvelle séance.
Seule une séance récente avec variation numérique permet cette confirmation.
Elle n’active ni la surveillance ni les notifications de position.

La politique qui sera utilisée pour la surveillance automatique refuse les
cours de secours, les données anciennes ou répétées, l’absence d’une
confirmation et toute couverture incomplète des opérations sur titres.
Une opération postérieure à la confirmation et au plus tard à la
nouvelle séance impose une revue des seuils. Rien ne déplace les seuils
automatiquement. Le [détachement officiel annoncé par TSMC](https://investor.tsmc.com/english/dividends)
du 10 décembre 2026 sert de cas de test, avec prix fictifs. Il n’existe
encore ni source de couverture complète validée, ni surveillance activée.

## Indice de comparaison de la séance

ORION conserve le marqueur de la colonne de variation avec la clôture
et l’empreinte du CSV. Le [rapport quotidien officiel de la TWSE](https://www.twse.com.tw/exchangeReport/STOCK_DAY?date=202609&response=html&stockNo=2330)
emploie `X` pour une séance non comparée (par exemple `X0.00`), distincte
d’une variation numérique nulle. Le cours brut et sa provenance restent
visibles dans les positions, mais une séance non comparée ou dont le
marqueur est absent ou inconnu n’alimente ni le P/L ni les constats de
seuil dans les positions et le widget. Ces cas bloquent aussi toute
future comparaison automatique. Les autres clôtures brutes documentées
conservent leurs règles actuelles.
Une valeur numérique ordinaire ne remplace jamais la vérification des
opérations sur titres depuis la confirmation de la base des seuils.

## Validation de l’ajout Hon Hai (`2317`)

La [notice de l’émetteur déposée auprès de SGX](https://links.sgx.com/FileOpen/Hon%20Hai%20Precision%20Industry%20Co.%2C%20Ltd.%20S%24700mn%20Currency-Linked%20Zero%20Coupon%20Conv.%20Bonds%20due%202029%20-%20Offering%20Circular%20dd%2017%20October%202024.ashx?App=Prospectus&FileID=64172#page=1)
identifie le code TWSE 2317 et exprime le cours de clôture de l’action
ordinaire locale en dollars taïwanais. Le [référentiel TDCC 11425](https://data.gov.tw/dataset/11425)
confirme l’action TW0002317005. Le 15 décembre 2026, l’export 11549
contenait une seule ligne 2317 pour la séance du jour (empreinte
`ce0d323eb531f6e28ae79db5c321a4bd87176bb5506f3816a438dbdba55ffc04`).
La notice confirme la devise : elle n’est ni stockée ni utilisée comme flux.

Aucune modification de la collecte, de l’export historique, du portefeuille
ou des alertes automatiques. Pas de nouvelle requête : la même réponse
11549 est filtrée localement. Les tests de CI utilisent des prix fictifs.

## Copie locale descriptive (16 décembre, candidat)

Après une lecture principale 11549 validée, ORION conserve uniquement les quatre prix, le code, la séance, le marqueur de comparaison et l’empreinte du CSV d’origine dans deux emplacements privés bornés (2330 et 2317). Le CSV intégral n’est pas enregistré. **Voir la dernière clôture conservée** fonctionne sans Internet et sans relancer la collecte. Une réponse indisponible ou de secours peut également montrer cette copie, séparément et explicitement non actualisée. La date de séance et le seuil existant de quatre jours restent visibles ; une date future ou une copie illisible est masquée. Une réponse principale plus ancienne ne remplace pas la copie, même après un recul de l’horloge ; une correction de même séance reste permise. Une copie future peut nécessiter la correction de l’horloge ou un effacement volontaire.

La copie ne permet jamais d’associer un cours, de calculer un signal, de modifier les positions ni de déclencher une notification. Relire le flux officiel pour une association manuelle. L’empreinte identifie l’export initial, elle ne certifie pas l’intégrité cryptographique de l’extrait local. Modifier le code efface le résultat affiché. **Effacer les clôtures conservées** supprime les deux emplacements de ce cache indépendant du portefeuille. Une autre lecture explicite encore en cours pourrait ensuite le remplir. Aucun transfert, export de sauvegarde, nouvelle requête, permission ou source. Le catalogue 11549 confirme la gratuité et la licence Open Government Data v1.0 ; aucun jeu réel publié dans GitHub. Les essais locaux utilisent uniquement des valeurs fictives.


## Recherche directe dans le pilote (16 décembre, candidat)

Dans Recherche d’actifs par nom, saisir TSMC, Taiwan Semiconductor Manufacturing, Hon Hai, Hon Hai Precision Industry, un des deux codes numériques ou la clé XTAI correspondante, puis choisir **Rechercher dans les deux cotations TWSE**. Aucun registre ni accès réseau requis. Les correspondances exactes restent limitées aux deux cotations déjà vérifiées en TWD. Les ADR et autres places ne sont pas assimilés ; les alias ambigus, dont Foxconn, sont refusés. Ouvrir explicitement la cotation puis lire le flux officiel ou la dernière copie locale. Aucun chargement de cours ni association automatique, aucun changement de couverture ou de licence. Les recherches Wikidata et registre privé restent distinctes.

## Analyse locale depuis la recherche pilote (17 décembre, candidat)

Le résultat exact offre aussi **Analyser un historique XTAI:2330 / TWD** ou **XTAI:2317 / TWD**. Importer volontairement un fichier JSON ou CSV autorisé : le titre et la devise doivent correspondre à la sélection, y compris au moment de la lecture effective. Le CSV propose la devise TWD ; une autre devise est refusée. Une erreur remplace le rapport et désactive les actions de ce rapport ; elle ne supprime pas un résumé déjà partagé volontairement. Les règles existantes d’analyse, de déclaration des ajustements, de backtest et de consentement au widget demeurent. La clôture officielle ou son cache ne sont jamais transformés en historique. Ce contrôle vérifie les métadonnées déclarées, pas la véracité du fichier ni les opérations sur titres ; aucune nouvelle couverture, collecte automatique ou alerte TWSE. Les imports libres et depuis le registre restent inchangés.


## De la clôture à l’analyse (17 décembre, candidat)

Dans l’écran de cotation TWSE, le bouton **Analyser un historique autorisé pour ce code** suit le code actuellement saisi (2330 ou 2317 uniquement). Il est indisponible pour les autres codes et pendant la lecture réseau. Il ouvre un import OHLC distinct, sans transférer ni convertir le cours affiché ou conservé. Pour ces deux clés exactes, la devise TWD est exigée aussi depuis le registre local, pas seulement depuis la recherche pilote. Les autres sélections et l’import libre restent inchangés. Aucun signal automatique ni nouvelle source ou donnée publiée.


### 17 décembre — cohérence de l’export 11549 et du cache Android (candidat)

Comme le collecteur Python, la lecture Android du jeu 11549 refuse une réponse
multi-séance, un code dupliqué ou une séance antérieure au 23 mai 2017,
même si l’anomalie se trouve dans une ligne non sélectionnée. La devise et
les OHLC des titres non vérifiés ne sont toujours pas interprétés. Le cache
local masque les copies antérieures à la borne sans effacement ; une réponse
valide ultérieure peut les remplacer. Cette limite conservatrice provient de
la [fiche officielle et de la réponse TWSE du 17 septembre 2025](https://data.gov.tw/dataset/11549).
Le secours 11548 n’est pas modifié ; aucune nouvelle association automatique,
aucun calcul ajusté, aucune alerte de position. Tests synthétiques des deux
pilotes et du cache ; CI du candidat requise avant fusion. Pas de changement
de la distribution code 4 en cours.


### 17 décembre — contrat de l’archive privée sur Android (candidat)

Le JSON généré par `export_twse_history.py` conserve sa source déclarée. Pour ce format exact, Android contrôle XTAI:2330 ou XTAI:2317, TWD, `adjusted: false`, absence de `price_basis`, dates depuis le 23 mai 2017, empreintes SHA-256 en minuscules et marqueurs de comparaison reconnus sur chaque séance. Un fichier incompatible est refusé ; la source exacte de cet export ne peut pas être déclarée sur un CSV. Le rapport indique explicitement que l’origine et l’exactitude ne sont pas authentifiées : les CSV sources ne sont pas inclus et les empreintes ne peuvent donc pas être recalculées depuis ce seul JSON. Les autres imports restent des déclarations utilisateur. Pas de backtest ajusté, de signal automatique ni de transfert vers une position à partir de cet export. Tests synthétiques des deux pilotes, CI candidate requise.


### 17 décembre — historique conservé sur Android (candidat)

Les lectures manuelles réussies du flux principal 11549 alimentent maintenant un historique local glissant de 250 séances maximum par cotation, sans autre requête. Le cache de dernière clôture garde son comportement : les lectures anciennes, les pannes et le secours 11548 n’alimentent pas l’historique ; un doublon identique ne crée pas de séance et une révision conflictuelle ne remplace pas l’archive. Si le stockage historique est invalide, il est conservé sans modification et le résultat courant signale le défaut. Au-delà de 250 séances, la plus ancienne est retirée. L’effacement des clôtures supprime aussi les deux historiques. Pas de récupération du cache préexistant ni d’historique avant activation.

Depuis l’analyse du titre sélectionné, le bouton « Analyser les séances TWSE conservées » relit ces données sans réseau ni fichier externe. Au moins 15 séances sont nécessaires. Le même contrat JSON descriptif que l’export privé Python est utilisé ; lacunes conservées, aucune stratégie ajustée, association aux positions, alerte automatique ou partage widget. Le stockage est privé à l’application (sauvegarde Android désactivée), aucune synchronisation ni collecte automatique supplémentaire. Pas de modification du candidat de distribution code 4. Tests de tampon Java et parcours instrumentés des deux titres avec données fictives ; validation du SHA en CI requise.


### 17 décembre — disponibilité de l’analyse locale

PR [110](https://github.com/Zanymonkey/Orion/pull/110) fusionnée sur le SHA candidat `8929c5b47ef9a83c2263bb4155596569f7c95b1d` après succès de la [CI Android](https://github.com/Zanymonkey/Orion/actions/runs/50083129376) sur API 26 et 35, y compris le parcours des historiques synthétiques, widget, signature jetable et mise à jour. Aucun essai physique ni certificat permanent.

Candidat suivant : l’écran d’analyse indique le nombre de séances locales réellement conservées (250 maximum), les dates extrêmes et le nombre encore requis jusqu’à 15. Une archive absente, invalide ou incompatible avec l’horloge ne permet pas de lancer l’analyse locale ; les imports externes restent disponibles. Les données anciennes restent consultables à titre descriptif et les dates ne prouvent ni fraîcheur ni continuité des séances. Le bouton est revérifié au retour dans l’écran, avant import et après chaque import ; aucun réseau, transfert, suppression implicite, changement de portefeuille ou notification. Tests synthétiques du seuil, des deux titres, du contenu invalide, de l’effacement et du parcours instrumenté ; CI exacte requise.


### 17 décembre — export local JSON depuis Android (candidat)

Depuis l’analyse de XTAI:2330 ou XTAI:2317, le bouton « Exporter les séances TWSE en JSON » est disponible à partir de 15 séances valides. Choisir volontairement un nouveau fichier JSON dans le sélecteur système (dossier local privé recommandé). Le JSON non chiffré contient uniquement les OHLC, dates, titre, TWD, source/licence, marqueurs et empreintes de l’historique choisi, jamais les positions ni les secrets. Aucun transfert réseau effectué par ORION ; un fournisseur de documents peut toutefois synchroniser ses dossiers. Le même contrat descriptif que l’analyse locale et l’exporteur Python est conservé. Sur un autre Android, ouvrir la recherche du titre correspondant puis « Importer un historique OHLC » et choisir ce JSON. Ne pas l’interpréter comme un cours ajusté, une sauvegarde de portefeuille ou une preuve d’authenticité. Les lacunes sont conservées.

L’historique est revalidé après le sélecteur puis capturé avant ouverture de la destination ; aucune modification du cache, aucun remplacement des positions, aucun import automatique dans le tampon. Après annulation, interruption, recréation de l’activité ou dépassement du délai, ne pas considérer un fichier vide ou incomplet comme exploitable. Le fournisseur peut ignorer l’interruption ; ne pas réutiliser cette destination incertaine, choisir un nouveau nom. Pas de nouvelle permission de stockage, de réseau, de tâche ou de dépendance. Tests instrumentés synthétiques de l’aller-retour, de l’identité des octets et des refus/erreurs ; sélecteur réel d’export et appareil physique non vérifiés. CI exacte requise.


### 17 décembre — collecte descriptive locale lors de l'actualisation Android (candidat)

Depuis l'écran d'accueil Android, activer volontairement « Conserver automatiquement les séances TWSE (TSMC et Hon Hai) ». L'option est désactivée par défaut et ne crée ni tâche ni horaire : elle réutilise le travail Android existant (actualisation du widget ou de l'application). Au plus une tentative par jour de semaine de Taipei à partir de 15 h 37, enregistrée avant la requête ; un échec, un redémarrage ou une désactivation/réactivation ne provoque pas de nouvelle tentative automatique le même jour. Les lectures manuelles restent possibles. Le planificateur, le réseau, les jours fériés et l'arrêt du téléphone peuvent empêcher la collecte : aucune continuité garantie. Un seul téléchargement 11549 sert les deux pilotes ; seul un extrait du jour de Taipei, intégralement validé par le parseur, peut enrichir l'historique descriptif. Une panne, un conflit ou un code absent ne remplace pas l'autre stock valide. Aucune mise à jour de la copie de cotation manuelle, des positions, des seuils, du widget de stratégie ou des notifications. Le secours 11548 n'est pas sollicité. Les séances restent privées et analysables à partir de 15. La désactivation conserve les séances ; « Effacer les clôtures conservées » révoque aussi la collecte et empêche un résultat automatique en cours de repeupler le stock. Tests instrumentés synthétiques ; CI exacte requise. Candidat de distribution code 4 non modifié.


### 18 décembre — disponibilité de l’analyse après collecte en arrière-plan (candidat)

L’écran d’analyse du titre sélectionné actualise le nombre de séances et les boutons d’analyse/export quand son archive change pendant que l’écran est au premier plan. La reprise de l’activité revalide aussi le stock. L’effacement retire explicitement les clés du cache en une seule écriture (l’écoute de `clear()` n’est pas garantie sous Android 8 : https://developer.android.com/reference/android/content/SharedPreferences.OnSharedPreferenceChangeListener). Le résultat d’une analyse déjà ouverte reste un instantané ; aucun recalcul ou signal automatique. Le test instrumenté synthétique couvre 14 puis 15 séances collectées automatiquement, l’analyse descriptive, un titre absent puis récupéré, un prix invalide préservant l’autre archive, le retrait du consentement et l’effacement sans rouvrir l’écran. Aucun rattrapage des séances manquantes. CI exacte requise ; pas de test physique.


### 18 décembre — volet Collecte TWSE (candidat)

Dans les réglages des volets du widget Android, cocher volontairement **Collecte TWSE** pour afficher le nombre de séances locales et la dernière date de séance de TSMC et Hon Hai, le seuil de 15 et l’état de la collecte automatique. Le volet est masqué par défaut ; les six volets existants restent inchangés. Décocher pour retirer cet affichage. Les informations sont visibles sur l’écran d’accueil, sans cours, position ni signal. Les dates ne garantissent pas la fraîcheur ou la continuité ; ouvrir ORION pour les détails et l’analyse. Pas de nouvelle requête ni de permission. Tests synthétiques, CI exacte requise.


### 18 décembre — résultat daté de collecte dans le widget (candidat)

Le volet facultatif commence par le résultat de la dernière tentative automatique à Taïwan : 0/2, 1/2 ou 2/2 historiques confirmés, ou résultat non confirmé, avec sa date. Un résultat absent, une collecte désactivée ou un état illisible ne sont jamais présentés comme une collecte réussie. Les nombres et dates de séances conservées restent séparés de la tentative ; ni l'un ni l'autre ne prouve la fraîcheur ou la continuité. Le seuil de 15 séances est inchangé. En taille compacte ou police agrandie, ouvrir ORION pour consulter les détails qui ne tiennent pas dans le widget. Aucun changement de consentement, source, fréquence, données publiées ou signal. Tests synthétiques du résultat et du rendu compact ajoutés à la CI existante.


### 18 décembre — extension manuelle MediaTek (candidat)

Recherche Android hors ligne par nom exact MediaTek/MediaTek Inc., code 2454 ou XTAI:2454, ou registre privé non ambigu. Ouvrir la cotation, puis lire explicitement la dernière séance ; même URL 11549, sans transmission du code, sans nouveau fournisseur ni fréquence. La source officielle d'identité est https://www.twse.com.tw/IIH2/en/company/stock.html?code=2454 ; voir également la vérification de devise dans `docs/twse-collection.md`. Le cache indépendant conserve jusqu'à 250 séances manuelles ; à partir de 15, utiliser l'écran Analyse et l'export privé existants. Aucun secours 11548, association de clôture, plan, backtest sur l'archive brute, volet automatique ou notification spécifique. Le bouton d'ouverture de position des deux anciens pilotes reste inchangé et n'est pas proposé pour MediaTek. La collecte automatique et le volet Collecte TWSE restent limités à 2330 et 2317. Aucun prix tiers republié. Tests synthétiques de recherche, source, refus, cache et analyse locale ; CI Android exacte requise, aucun appareil physique ni lecture réseau réelle MediaTek revendiqués.
