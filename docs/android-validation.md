# Android validation

**Current distribution rule (27 December 2026):** the installation directions below are historical test notes, not a user delivery. Codes 3, 4 and 5 are withdrawn. Use only the existing private code 6 qualification path described in the [README](../README.md); a durable signature and physical validation are still required. Do not install a CI preview or uninstall an existing app containing data without a verified encrypted backup. No signing key or password is to be shared.

13 December 2026: [build 4](https://github.com/Zanymonkey/Orion/actions/runs/49039123248) succeeded for commit `5d3b4b83f1c50d1ca29f7973c59bb9cd7cc6f063`. APK signature v2 verified, min SDK 26, target SDK 35. Artifact `orion-android-debug` available until 19 December 2026. Unit-test task reported NO-SOURCE; no device installation or widget runtime test was performed. Debug prototype, not a V1 delivery.

## Native public feed integration
The app and two widget pages read existing public ORION JSON over HTTPS, using fixed endpoints, no redirects, bounded response, timeouts, Android JobScheduler, and private cache. Only source-health counts and ORION alert titles are displayed; no new provider data is republished. No portfolio, credentials or trading. Feed timestamp and failed fetches are visible; radar older than 3h and alert publication older than 48h are labelled stale (not a claim that no alerts occurred). Android widget requests hourly refresh; actual scheduling may be delayed by Android. Refresh on app open or button, without overlapping scheduled jobs. No push yet. Three other pages explicitly remain unimplemented.

The pure Java check runs in CI before lint and APK compilation. Native JSON parsing, Android lifecycle, launcher behaviour, offline recovery and physical device testing still require verification. No added runtime or test libraries. Existing source licensing review remains outstanding, especially SEC and commercial feeds; do not extend redistribution before review.

## Installation and next steps
Android: open a successful Actions build, download the debug artifact ZIP, extract app-debug.apk, and install with Android's normal trusted-source prompts. Debug signature is for testing only; successive CI builds may have different signing keys and cannot update each other. Do not uninstall if local data would be lost without backup. Long-term distribution requires a stable securely held signing key. Add the ORION widget from the launcher's widget picker. No physical installation verified.

iPhone: PWA via Safari Add to Home Screen; no native iOS widget yet. Mac: browser or installable PWA where supported. Windows: browser or installable PWA where supported. PWA URL: https://zanymonkey.github.io/Orion/ (deployment and installation not verified here). Neither PWA nor browser shortcut is a native system widget.

Next: verify build and pure Java checks, add emulator installation/widget tests, connect approved market prices and reproducible analysis, position tracking, customization and notifications. Review source terms and schedule reliability. No paid runners or services added.

## 13 December — build 5 and ECB integration
Build 5 [passed](https://github.com/Zanymonkey/Orion/actions/runs/49094943942): Java checks, lint, assembly, signature/manifest verification and [debug artifact](https://github.com/Zanymonkey/Orion/actions/runs/49094943942/artifacts/16667908182) (expires 20 December). No device runtime test. Review revealed missing ACCESS_NETWORK_STATE for network-constrained JobScheduler at target SDK 35: https://developer.android.com/about/versions/14/behavior-changes-14 . Added permission and CI manifest check; no dangerous permission. New sixth widget page and app section fetch daily ECB reference rates directly over HTTPS. No dataset committed, no key, no subscription. Source https://www.ecb.europa.eu/stats/policy_and_exchange_rates/euro_reference_exchange_rates/html/index.en.html ; reuse terms https://www.ecb.europa.eu/services/using-our-site/disclaimer/html/index.en.html (accurate attribution, identify transformations). Display USD/GBP/CHF/JPY per EUR unchanged; informational only, not executable quotes. Requests follow existing refresh schedule, no new server jobs; four-calendar-day staleness heuristic (not TARGET holiday calendar), failure retains cached fixing. Synthetic XML tests cover malformed, oversized, duplicate, future and DTD cases. New build and runtime tests pending. Standard public GitHub runners free per https://docs.github.com/en/actions/concepts/billing-and-usage ; retention remains 7 days, no paid runner or quota change. Next: verify current build; emulator test app launch, widget pages and network job; integrate name search, authorized equity data and reproducible analysis. SEC and commercial RSS licensing/availability remains unresolved.

## 13 December — build 6 verified; native page selection and emulator gate
[Build 6](https://github.com/Zanymonkey/Orion/actions/runs/49106434454) succeeded for `ce4922746fa6e82af1c6fbe06993a5444c284928`: Java checks, lint, APK build, signature and network-permission check passed. [Debug APK ZIP](https://github.com/Zanymonkey/Orion/actions/runs/49106434454/artifacts/16673301135) expires 20 December at 11:56 UTC. Still not a runtime or physical test.
This change adds native checkboxes to select widget pages, shared across widget instances. Existing page order and default six pages remain; at least one must stay enabled. Each widget retains its own current page, skipping disabled ones. Portfolio, strategies and assistant remain explicitly unimplemented natively. No additional permissions, dependencies or financial data.
CI now exhaustively checks all 63 nonempty page masks and provisions an API 35 emulator after APK assembly/signature verification. The separate test APK installs and launches the activity, checks provider discovery, applies the actual six RemoteViews, verifies their title/body/navigation and exercises page configuration persistence. It does not test actual launcher placement, touch gestures on the home screen, physical Android devices, live network responses, financial analysis or notifications. Runtime checks are pending the new CI run; the debug APK upload remains before the emulator gate. Public standard Linux GitHub runners have free use and Android acceleration: https://docs.github.com/en/actions/reference/runners/github-hosted-runners . SDK emulator CLI: https://developer.android.com/studio/run/emulator-commandline . No paid runners or increased artifact retention. 
Next: inspect new CI logs, fix failures before claiming emulator validation; add offline/cache and widget host interaction tests; connect authorized equity search, historical prices and reproducible strategies to native UI. Stable distribution signing and full runtime validation remain open.

## 13 December — build 10 evidence and next emulator gate
[Build 10](https://github.com/Zanymonkey/Orion/actions/runs/49151627177), commit `23c56a2b02e2e691172e25c6ba90182f7beac978`: all 63 page-mask configurations and 13 synthetic ECB checks passed; lint, debug assembly, v2 signature and test APK assembly passed. Gradle unit-test task was NO-SOURCE. [Debug artifact](https://github.com/Zanymonkey/Orion/actions/runs/49151627177/artifacts/16692147279) expires after seven days. Runtime gate failed before installation: emulator could not find orion-ci.ini, although KVM was usable. Commit `ea2c953fbf4844677a0598b52fc189c74b2ba0d7` sets explicit shared AVD paths and verifies discovery without relaxing runtime checks. [Next run](https://github.com/Zanymonkey/Orion/actions/runs/49166111682) was in progress at review. No physical or live-data test claimed. Next: inspect outcome; if successful, extend runtime checks for cache freshness and launcher interactions, then integrate authorized equity search and strategy data into native app. No paid services, new permissions or credentials introduced by this workflow correction.

## Analyse et backtest natifs

Dans l’APK, ouvrir **Analyser un historique de cours** puis sélectionner un JSON OHLC autorisé depuis Android. Le format est partagé avec la PWA : `symbol`, `currency` (trois lettres), `source`, `adjusted` (booléen) et `bars` (dates ISO croissantes, prix numériques `open`, `high`, `low`, `close`). Le lecteur borne le fichier à 5 Mo et 20 000 séances. Le calcul se fait en mémoire sans transfert réseau ni copie persistante. L’écran affiche la source déclarée, les dates et le SHA-256 du fichier exact.

Les indicateurs, le signal et le backtest reprennent `analytics.py`, `strategy.py` et `backtest.py`. Le signal courant exige une clôture datant de 0 à 7 jours et un historique déclaré ajusté. Le backtest exige 62 séances au minimum et un historique déclaré ajusté sans date future. Il utilise un capital initial de 10 000 dans la devise du fichier, un risque de 1 % et 0,1 % de frais par côté. Le stop est prioritaire lorsque stop et objectif sont touchés dans la même séance. Le rapport affiche aussi le rendement d’un achat-conservation, la baisse maximale et le nombre de trades clôturés. Vérifier la source et les ajustements auprès du fournisseur. Importer uniquement des historiques autorisés et conserver ces fichiers hors du dépôt.

La CI compare le calcul Java au moteur Python sur des données de test déterministes. Le test instrumenté couvre l’ouverture de l’écran, la lecture JSON et l’affichage du rapport sur des données de test. La recherche d’actifs, la collecte autorisée de séries OHLC, les positions privées et les alertes sur positions restent des étapes distinctes. Les résultats d’un backtest décrivent le fichier et les hypothèses utilisés.

## Recherche d’actifs par nom

Dans l’APK, ouvrir **Rechercher un actif par nom** et soumettre le nom à Wikidata. La recherche francophone interroge un catalogue international. Elle privilégie les identités dont la fiche contient des symboles, des ISIN ou des identifiants de marchés. Les liens ouvrent la fiche Wikidata et permettent de contrôler ses références. Les symboles, ISIN et marchés peuvent désigner plusieurs titres ou inclure des cotations historiques. Vérifier la correspondance et le statut auprès de la place ou de l’émetteur. Une correspondance sans métadonnées peut désigner une autre entité portant le même nom. Aucune couverture exhaustive n’est garantie.

La requête envoie le nom saisi à l’API publique de Wikidata. Le code identifie son client, borne les réponses et ne stocke ni les noms recherchés ni les résultats. Les données structurées sont publiées sous [CC0](https://www.wikidata.org/wiki/Wikidata:Licensing). Les documents cités dans les fiches et les données de marché associées peuvent avoir leurs propres licences. La recherche n’importe aucun historique et n’active aucun fournisseur payant.

## Positions et observations de seuil locales

**Gérer les positions locales** enregistre jusqu’à 100 positions longues agrégées par `PLACE:SYMBOLE` et devise. Saisir quantité, prix d’entrée moyen, stop et objectif. Pour actualiser une position, importer un OHLC qui identifie exactement le même titre et la même devise, vérifier la base des prix, puis choisir **Associer la clôture à une position** et enregistrer. Une clôture plus ancienne que celle déjà enregistrée est refusée. Le rapport indique la date, la source déclarée, le SHA-256 et le P/L latent à cette clôture. Il signale les seuils touchés en clôture dans les sept derniers jours. Cette observation ne vérifie ni les seuils intrajournaliers, ni le prix d’exécution, ni le prix en temps réel. Il n’y a pas de notification en arrière-plan.

Les enregistrements se trouvent dans le stockage privé Android de l’application, avec la sauvegarde Android désactivée. Le widget ouvre les écrans de positions et d’analyse sans afficher les positions sur l’écran d’accueil. La désinstallation ou l’effacement des données Android supprime les enregistrements. Le suivi local ne synchronise pas les données avec la PWA.

## Reprise du développement

Avant une publication, récupérer `origin/main` et la branche de travail. Comparer les têtes et intégrer les changements distants avant les tests et le push. Les commits et les exécutions Android Actions permettent de reprendre depuis une autre session. Continuer avec les sources OHLC dont l’accès et l’usage sont autorisés, puis tester le cache et les observations sur appareil physique. Le workflow Android utilise les runners Linux standard du dépôt public. L’APK de débogage est disponible depuis l’exécution qui l’a produit, pendant sept jours.

## Notifications locales et fraîcheur du widget
Dans l’application, activer **Notifications des alertes publiques prioritaires**, puis autoriser les notifications Android si demandé. Cette option est désactivée par défaut. Elle programme une vérification en arrière-plan environ toutes les heures, même sans widget installé. Android peut la différer et l’accès réseau reste nécessaire. Pas de service de push, de compte ou de donnée de portefeuille.

Le téléphone notifie la plus récente alerte publique `high` publiée après l’activation lors d’un rafraîchissement admissible. Les alertes déjà vues, trop anciennes, datées dans le futur ou issues d’un flux périmé ne sont pas notifiées. Ce n’est ni du temps réel ni une garantie de livraison de chaque alerte. Désactiver l’option annule la vérification périodique propre aux notifications. L’app et le widget continuent à actualiser leur vue normalement.

Le volet Alertes distingue la date de publication de l’alerte et celle du flux. Si le réseau échoue ou renvoie un instantané plus ancien, les dernières données valides restent visibles avec leur ancienneté, sans prétendre à une actualisation réussie. Le flux ne contient ni cours en temps réel ni informations sur les positions privées.

## Résumé privé du portefeuille dans le widget
Le volet Portefeuille affiche par défaut un raccourci vers les positions locales.
L’option **Afficher le résumé du portefeuille dans le widget** révèle sur
l’écran d’accueil uniquement des nombres agrégés : positions, clôtures
importées au stop, à l’objectif, entre seuils ou indisponibles. Ni titre,
identifiant, prix, montant ni quantité ne sont affichés. Les nombres restent
visibles pour toute personne ayant accès à l’écran d’accueil : désactiver
l’option pour les masquer. Les clôtures sont des imports datés et non des
cours en direct. Les valeurs de plus de sept jours n’activent aucun seuil
dans ce résumé.

Le candidat d’origine a passé le [build Android 49269364660](https://github.com/Zanymonkey/Orion/actions/runs/49269364660).
Le build de l’intégration vérifie le résumé et les autres parcours ensemble.

## Continuité des mises à jour Android
Le build de test compile deux versions avec le même certificat de débogage
jetable du runner, vérifie les empreintes des APK et du certificat séparément,
installe la première sur Android 15, crée une position synthétique et modifie
les réglages du widget. L’installation de la seconde se fait sans désinstaller
la première. Le test vérifie la conservation de la position, de la provenance
de sa clôture et des réglages, ainsi que l’affichage agrégé du widget.

Seul l’APK de base est fourni comme artefact. Un résultat vert ne prouve pas
que deux APK issus de runners différents sont compatibles. Le certificat peut
être différent d’un build CI à l’autre : ne pas désinstaller une version
contenant des positions pour en essayer une autre. Le test ne crée ni
certificat de distribution ni procédure de récupération de données.
[Conditions de mise à jour Android](https://developer.android.com/google/play/app-updates).

## 14 décembre — état effectif des notifications (candidat)

Le contrôle local distingue l’opt-in ORION des réglages Android : permission globale, canal désactivé ou absent, et présence du job périodique existant. L’écran relit ces états au retour dans l’application. Une planification ne garantit pas la ponctualité des notifications. Si le job est absent, l’option indique comment le réactiver explicitement ; le statut ne crée aucun job. Les notifications bloquées par Android ne sont pas rejouées ensuite (politique existante de déduplication). Le canal est vérifié avant d’émettre. Aucune nouvelle permission, dépendance, requête ni horaire. Les tests déterministes couvrent les 16 combinaisons d’état et les 11 contrôles historiques ; le test instrumenté couvre notamment notification effective, date future, doublon, job absent, désactivation avec avis actif et annulation du job. Les 27 contrôles Java ont réussi localement ; le test instrumenté du candidat attend la CI. Pas de test physique ni modification des réglages Android réels de l’utilisateur.

## Bulletin natif des alertes publiques hors connexion

**Consulter les alertes publiques** ouvre sur Android jusqu’à 50 entrées du
dernier bulletin valide, datées, triées et dédupliquées par identifiant.
ORION conserve le bulletin sur l’appareil en cas de panne ou de flux invalide,
indique son ancienneté et distingue cache absent, bulletin vide et échec
d’actualisation. La liste est un instantané : une alerte retirée du flux n’est
pas conservée lors d’une publication valide ultérieure.

L’option reste facultative et produit au maximum une notification par
relevé. Quand le bulletin contient plusieurs nouvelles alertes prioritaires
admissibles, la notification affiche leur nombre et jusqu’à trois titres
distincts. Pour une seule alerte, la présentation ne change pas. Rouvrir le
cache ou relire le même bulletin n’en déclenche aucune. La notification ouvre le
bulletin natif et ne requiert pas de navigateur. Aucun nouvel horaire,
service, compte ou stockage distant. La liste concerne uniquement le flux
public, pas les positions ni les seuils privés.

## Vérification de la version Android minimale

La CI compare le comportement de l’APK sur Android 8 (API 26, minimum déclaré)
et Android 15 (API 35). Elle vérifie la version réelle de chaque émulateur,
installe le même APK et vérifie notamment le widget, les cotations TWSE, les
notifications et la sauvegarde chiffrée avec des données synthétiques.
L’API 35 garde aussi le contrôle de mise à jour sans perte de données.
Cette couverture ne remplace pas un essai sur téléphone physique.


## 15 décembre — parcours de consentement Stratégies (candidat)

Reprise depuis `4a7e99bcd5430632027a8a406c35db2345c968e8` (main, aucun PR ouvert au contrôle initial).
Les [tests Android API 26/35](https://github.com/Zanymonkey/Orion/actions/runs/49479502312)
et les [tests Python après PR 36](https://github.com/Zanymonkey/Orion/actions/runs/49483249156)
sont confirmés réussis. Le workflow Android existant utilise des runners publics standard,
les tests du widget et la répétition de signature jetable restent obligatoires.

Le bouton de partage utilise le même dialogue de confirmation que le nouveau test instrumenté.
La confirmation est refusée si l'instantané n'est plus celui de l'analyse courante ou si
l'activité est fermée. Le test part du véritable import synthétique ajusté, vérifie
l'annulation, la confirmation explicite, le contenu minimal (date et statut seuls),
la conservation de l'ancien partage lors d'un import refusé, le masquage et le refus
d'une confirmation devenue obsolète. Il restaure les préférences après le test.
Le dialogue est ouvert par la méthode utilisée par le bouton, sans automatiser le
sélecteur de fichiers ni la pose physique du widget. Aucun changement de format,
permission, source, horaire, dépendance ou rétention d'artefacts.

Compilation et exécution des nouveaux tests à confirmer en CI : accès Git direct
indisponible (DNS) et SDK Android non disponible dans l'environnement local.
Aucun téléphone physique ni série réelle testé, aucune clé permanente créée.
Gratuité des runners publics standard : https://docs.github.com/en/actions/concepts/billing-and-usage ;
quota de stockage du compte non accessible.
Reprise : vérifier le SHA exact du PR et sa CI avant fusion, corriger si nécessaire,
puis poursuivre le parcours de données autorisées et le test réel du widget.
Ne pas activer d'alerte automatique sur clôture TWSE brute sans couverture vérifiée
des opérations sur titres et base de comparaison compatible.

### Taille du bulletin public

Le lecteur Android accepte jusqu’à 256 enregistrements à la réception,
sous le plafond de transport existant de 512 Kio. Il valide tous les
enregistrements avant de trier du plus récent au plus ancien et de
dédupliquer par identifiant. Le widget et l’écran conservent au plus les
50 alertes uniques les plus récentes ; ce nombre ne représente pas un
historique complet. Un bulletin invalide ne remplace jamais le dernier
bulletin valide. La règle de notification et de non-rejeu est inchangée.

Les anciens APK restent limités à 50 enregistrements entrants. Le
producteur doit donc limiter le fichier public `data/alerts.json` à 50
alertes et archiver les alertes sortantes séparément sans les supprimer
de l’historique. Cette compatibilité de publication est distincte du
lecteur et doit être vérifiée avant tout premier dépassement.

## 15 décembre — contrôle du manifeste de distribution (candidat)

Reprise depuis main `07b545455a06b729abcc9c2ab4d7dbb76d9978f8`, aucun PR ouvert au
contrôle initial. [CI Python 49524879865](https://github.com/Zanymonkey/Orion/actions/runs/49524879865)
et [CI Android 49528798906](https://github.com/Zanymonkey/Orion/actions/runs/49528798906)
réussies, dont les tests API 26/35 avec le jeu historique AAPL autorisé.
L'APK de débogage de cette CI est disponible jusqu'au 22 décembre ; ce
n'est pas une distribution signée durablement.

Le vérificateur de l'APK signé refuse désormais un manifeste dont la cible
n'est pas API 35, un code de version hors de l'intervalle de distribution
1–2100000000 et, avec `--expected-version N`, un code de version différent
de celui attendu. Le reçu JSON indique aussi `target_sdk`. Cette politique
s'applique aux deux APK lors d'un contrôle de mise à jour ; la cible devra
être revue explicitement en cas de migration du SDK. La répétition de
signature jetable en CI exige la version 3 qu'elle a construite.

Cinq tests Python déterministes réussis localement avec des réponses SDK
simulées (manifeste, certificat, version, mode debug et mise à jour).
Ils ne vérifient pas une signature réelle : la CI du candidat doit encore
passer intégralement, sans modification de ses exigences de sécurité.
Aucun SDK Android local, téléphone physique ou clé permanente utilisé.
Les outils de signature restent locaux ; la clé doit rester hors du dépôt
et ne doit jamais être envoyée à ChatGPT. Ne pas désinstaller un ancien
APK sans sauvegarde chiffrée vérifiée. Documentation Android :
https://developer.android.com/studio/publish/app-signing

Aucun nouveau service, fournisseur, horaire, permission, dépendance ou
rétention. Runners publics standard gratuits selon
https://docs.github.com/en/actions/concepts/billing-and-usage ; quota global
du compte inaccessible. Le fichier LICENSE à la racine est absent :
ne pas présumer d'une licence de redistribution générale du code.
Prochaine reprise : vérifier le SHA et la CI du candidat, puis poursuivre
l'intégration de données autorisées et la préparation de la distribution
avec une clé privée durable. Ne pas activer les alertes sur clôtures TWSE
brutes sans couverture vérifiée des opérations sur titres.

### Widget en format compact

La commande « Volet suivant » occupe une zone tactile de 48 × 48 dp
dans l’en-tête, séparée du texte défilant des autres écrans. Dans le
volet Alertes, la fraîcheur du bulletin passe avant le titre, qui est
abrégé. Les dates complètes et le bulletin restent consultables dans
ORION. Le test instrumenté mesure les vraies vues du widget en
180 × 140 dp avec police normale et agrandie ; il vérifie les limites
du bouton et la visibilité du statut « Périmé ». Cette mesure ne
remplace pas un essai d’ajout ni une pression dans un lanceur physique.


## Sélecteur de fichiers système : annulation JSON et CSV

Le test Android ouvre les deux boutons d’import de l’écran Analyse et
attend le vrai sélecteur DocumentsUI de l’image Android, sans intercepter
l’intent. Il annule avec Retour et vérifie que le résultat brut
précédemment accepté, son bouton d’association et l’état du widget
restent inchangés. La suite poursuit ensuite l’association existante.
Ce test ne sélectionne aucun fichier dans DocumentsUI ; la remise d’un
URI réel et la validation de la provenance via cette interface, le
lanceur physique et l’essai sur téléphone restent distincts.


## Ajout du widget depuis l’application

Sur Android 8 ou plus, **Ajouter le widget à l’écran d’accueil** demande
au lanceur compatible d’ouvrir sa confirmation. Un accord de l’API
signifie seulement que la demande a été transmise : c’est la confirmation
dans le lanceur qui ajoute le widget. Sinon, utiliser le sélecteur
manuel. [Documentation Android](https://developer.android.com/develop/ui/views/appwidgets/discoverability).

Le test émulateur exige une confirmation dans le vrai lanceur de test,
un widget effectivement lié, le volet Radar avec la fraîcheur sur
l’écran d’accueil, puis un appui sur **Volet suivant**, sans ouvrir
l’application. Il ne couvre ni les lanceurs tiers, ni un téléphone
physique, ni la version signée avec la future clé de distribution.


## 15 décembre — diagnostic du lanceur Android 8 (candidat)

Reprise depuis main `329303de157fc51e1cc2e07f14be33482fb4023a`, sans PR ouverte au contrôle.
La PR 54 est intégrée et sa [CI principale](https://github.com/Zanymonkey/Orion/actions/runs/49613494721) réussie. La PR 55 a passé sa [CI candidate](https://github.com/Zanymonkey/Orion/actions/runs/49616105694), mais la [CI après fusion](https://github.com/Zanymonkey/Orion/actions/runs/49617437215) échoue sur API 26 : après confirmation du lanceur, le widget est lié et le test atteint `home`, puis l'instrumentation signale « Process crashed. » avant la validation de la navigation. Sur API 35, pose réelle dans le lanceur d'émulateur, navigation et continuité réussissent. La cause du crash n'est pas établie : le journal ne contenait que la sortie hôte de l'émulateur.

Le candidat recueille à l'échec, avant arrêt, les tampons Android de crash et événements de processus bornés, uniquement sur l'émulateur CI dont le SDK a été vérifié. Aucun bugreport complet, journal de téléphone ou export privé. Les erreurs de diagnostic ne masquent jamais le code d'échec ; tous les marqueurs de réussite existants restent obligatoires. Huit tests locaux avec ADB simulé réussis, dont crash, absence du marqueur du lanceur et journaux indisponibles ; syntaxe Bash vérifiée. Ces tests ne reproduisent pas le crash réel. Documentation Logcat : https://developer.android.com/tools/logcat.

Aucune modification de l'application, de ses permissions, dépendances, sources, horaires, runners ou rétention. Les runners publics standard sont gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; quota global non accessible. Aucun téléphone physique ni clé permanente utilisé. Reprise : vérifier la CI exacte du candidat, examiner les traces de crash si l'échec se répète, corriger la cause et confirmer les deux API avant fusion ; même si le candidat réussit, ne pas considérer la cause intermittente résolue sans preuve. Poursuivre la distribution signée et les historiques autorisés sans activer de seuil automatique TWSE brut.

### Isoler la preuve de pose après le diagnostic API 26

Le [journal exact du 15 décembre](https://github.com/Zanymonkey/Orion/actions/runs/49620954249/job/152815766407)
situe l’exception après l’accord du lanceur : le service système AppWidget
renvoie une exception pendant le rafraîchissement du cache d’accessibilité.
La pile ne passe pas par le rendu du widget ORION. Le test de pose s’exécute
désormais séparément, après le démarrage, les tests locaux et, sur API 35,
la vérification de mise à jour. Même si la pose échoue, ces résultats
restent distincts et la CI entière reste en échec.

Sur Android 8 uniquement, l’instrumentation limite ses événements
d’accessibilité aux changements de fenêtre et relit les nœuds à la demande
avec l’API publique [UiAutomation](https://developer.android.com/reference/android/app/UiAutomation).
Elle évite d’inspecter le lanceur entre le clic de confirmation et la
liaison du widget, sauf si un vrai dialogue système demande une confirmation
supplémentaire. Tous les contrôles restent obligatoires : bouton ORION,
accord du lanceur, liaison réelle, contenu et fraîcheur sur Accueil,
puis navigation effective vers le volet Portefeuille. Pas de nouvelle
tentative automatique ni de modification de l’application distribuée.

### Sélection réelle d’un historique JSON (candidat)

Sur l’émulateur CI Android 15 (API 35), le bouton d’import JSON ouvre le
sélecteur système. Le test choisit une bibliothèque de test, puis un
document synthétique,
et attend que l’activité ORION lise le véritable URI remis par Android
et affiche les quinze séances. Le fournisseur en lecture seule n’existe
que dans l’APK d’instrumentation, est protégé par `MANAGE_DOCUMENTS`
et ne donne accès qu’à cette fixture. Aucun droit de stockage étendu,
contournement du sélecteur, réseau ou historique réel n’est nécessaire.
L’import doit rester descriptif : aucun backtest, transfert de clôture
au portefeuille ou partage de stratégie dans le widget. Ce candidat
ne valide pas la sélection d’un CSV ni un téléphone physique. Sur Android 8,
la vérification du flux de l’archive synthétique et l’ouverture/annulation
réelles des sélecteurs JSON et CSV restent obligatoires comme avant, mais
pas la remise d’un URI sélectionné : la tentative de sélection n’est pas
revenue dans ORION sur [le run API 26](https://github.com/Zanymonkey/Orion/actions/runs/49629769735/job/152847355830).
L’import complet via le sélecteur reste à vérifier sur cette version.

### Transition de confirmation sur Android 8 (candidat)

Après la PR 57, [la CI principale](https://github.com/Zanymonkey/Orion/actions/runs/49632373337/job/152856669731)
a confirmé l’import JSON sur API 35 et le démarrage release et le runtime
sur API 26, mais le test du lanceur API 26 a de nouveau rencontré
l’exception système de cache d’accessibilité, entre l’attente de
confirmation et la trace « accepted ». Vider le cache avant la recherche
du bouton ne suffit pas : cette recherche le repeuple. Sur API 26, le
test vide désormais le cache via `UiAutomation.setServiceInfo` juste
avant d’agir sur le bouton effectivement trouvé. La recherche et le clic
sont faits dans une seule traversée et le test ne rejoue pas un clic
refusé. L’accord normal, la liaison et la navigation restent obligatoires.
Cela ne change ni l’application, ni les permissions, ni l’accessibilité
des utilisateurs. La [source d’Oreo](https://android.googlesource.com/platform/frameworks/base/+/android-8.0.0_r1/core/java/android/app/UiAutomation.java)
confirme l’effacement du cache, pas l’absence future d’un crash.

## Publication du prototype après les tests — 16 décembre 2026

PR 67 fusionnée après lecture du diff et vérification du SHA candidat `d2094bdbec278959375acb1da4dc9b8a90651d85` dans le journal de checkout de la [CI 49688806953](https://github.com/Zanymonkey/Orion/actions/runs/49688806953). Tous les contrôles du job, dont les émulateurs API 26 et 35, ont réussi. PR 23 et 24 déjà intégrées. Reprise depuis main `17ba91409725cca942f363f7efd3f3101baeff4b`, sans autre PR ouverte au contrôle ; [CI main 49697221544](https://github.com/Zanymonkey/Orion/actions/runs/49697221544) en cours, non relancée.

Le candidat déplace la publication de `orion-android-debug` après les deux tests d'installation, widget et continuité applicables et le nettoyage des APK de répétition. Le SHA-256 du debug de base est enregistré après les contrôles SDK, avant la construction du debug de mise à jour ; il est vérifié avant chaque smoke test et une dernière fois avant l'upload. Si le fichier manque, a changé ou si un contrôle précédent échoue, l'upload n'est pas exécuté. Le ZIP, le nom de l'APK et la rétention de sept jours restent inchangés. Les anciens artefacts éventuellement publiés avant échec ne sont pas supprimés : ne télécharger que depuis un run entièrement réussi. Aucun contournement de signature ; le debug reste un prototype, pas une distribution durable.

Quatre cas synthétiques locaux avec GNU sha256sum : original accepté, remplacement refusé, original restauré accepté, fichier absent refusé. Neuf assertions structurelles sur le workflow (unicité du bloc de publication et du contrôle SDK, deux smoke tests, ordre de capture, contrôles et nettoyage, trois vérifications, contrat d'artefact inchangé et absence de publication inconditionnelle). CI Android réelle du candidat requise avant fusion ; aucun APK physique ni clé permanente ni cours réel testé. Le contrôle n'empêche pas une substitution concurrente malveillante entre deux lectures ; le runner doit rester de confiance.

Les six workflows existants ont été lus ; aucun autre changement de permission, fournisseur, dépendance, horaire, rétention ou licence. Dépôt public, runners standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; 166 artefacts actifs, 19 892 727 octets au relevé, quota global inaccessible. Suite : vérifier la CI main et le SHA exact du candidat, puis données autorisées, parcours financiers intégrés et distribution signée à clé privée stable. Les alertes automatiques TWSE brutes restent désactivées.

## Sélecteur réel Android 15 : récupération bornée de la bibliothèque — 16 décembre 2026

PR 88 fusionnée après [CI candidate réussie 49826159283](https://github.com/Zanymonkey/Orion/actions/runs/49826159283), reprise sur main `2240afaa4b5af91002add85df856627ce6bbc490`. Aucun autre PR ouvert au contrôle. [CI main 49830680229, tentative 1](https://github.com/Zanymonkey/Orion/actions/runs/49830680229/attempts/1) en échec sur API 35 : DocumentsUI reste au premier plan, le document synthétique n'est pas visible et le seul libellé relevé est `sdk_gphone64_x86_64`. La comparaison du SHA candidat et du SHA main montre seulement deux fichiers de données publiques différents, aucun changement Android entre eux. La cause exacte de l'échec intermittent n'est pas démontrée. Une seule relance du job en échec sur ce SHA a été demandée ; ne pas relancer tant qu'elle est en cours.

Le candidat ne change que les tests : si la racine a reçu le clic mais que le nom de la fixture n'apparaît pas, et seulement si DocumentsUI reste au premier plan, journaliser le premier échec, rouvrir les racines et toucher le libellé visible de la bibliothèque synthétique (sans action sur un ancêtre du nœud). Une seule récupération de navigation avant la sélection du document ; aucune répétition d'un clic de sélection, aucun succès si le fichier reste introuvable, aucun contournement du sélecteur. Les preuves existantes de retour dans ORION, de lecture réelle de l'URI, d'affichage, de widget et de mise à jour restent obligatoires. La première erreur est attachée à un second échec de navigation. Un résultat vert ne prouvera pas à lui seul la cause ni la disparition de l'intermittence.

Sept scénarios JVM locaux réussis pour le helper de navigation et son test : succès direct, récupération, échec persistant, perte du premier plan, échec de clic racine, échec de clic document, échec du second clic racine. Fixtures synthétiques ; pas de SDK ou émulateur local utilisé. Intégration instrumentée et CI Android complète à vérifier avant fusion. Les six workflows ont été relus ; aucun changement de permission, fournisseur, dépendance, horaire, rétention ou donnée tierce. Dépôt public : 200 artefacts actifs, 25 240 674 octets au relevé paginé ; quota global inaccessible. [Runners standard publics gratuits](https://docs.github.com/en/actions/concepts/billing-and-usage). Aucun achat, certificat permanent ou téléphone physique testé.

Suite : vérifier le résultat de la tentative 2 sur main et la CI du SHA candidat ; en cas de nouvelle panne, analyser les journaux de sélection et ne pas déclarer la livraison. Continuer les parcours financiers intégrés et la distribution Android durable avec clé gardée en privé. Ne pas désinstaller l’ancien APK sans export chiffré vérifié ; aucune activation des alertes automatiques TWSE.


## 20 décembre — diagnostic de planification du widget (candidat)

PR #169 fusionnée sur `14d914959a1a968a6ff9fd81963fca12d2b518ba` après revue de `b1e97260b90130cc143c30906817ccae2d85016b` et [CI exacte 50562326635](https://github.com/Zanymonkey/Orion/actions/runs/50562326635) réussie ; [CI main précédente 50567062974](https://github.com/Zanymonkey/Orion/actions/runs/50567062974) réussie, [CI main après fusion 50572613316](https://github.com/Zanymonkey/Orion/actions/runs/50572613316) encore en cours. #170 : [CI exacte 50567147996](https://github.com/Zanymonkey/Orion/actions/runs/50567147996) verte, attendre la CI main et réexaminer conflits et SHA avant fusion. Les deux branches existantes n'ont pas été modifiées.

Le widget ignorait silencieusement l'absence de JobScheduler et sa recherche de job existant pouvait lever une exception hors du traitement d'erreur. Le candidat signale l'échec de planification sans remplacer la couverture datée ni les autres caches, distingue cette erreur d'un échec de collecte et ne considère pas l'acceptation d'une demande comme une collecte réussie. La tentative de rendu est protégée après enregistrement du diagnostic. Même identifiant, déduplication, réseau et backoff ; aucun horaire ni permission supplémentaire. Douze contrôles Java locaux sur les deux méthodes isolées (Java 21 ciblant Java 17), dont refus de demande, exceptions et libellés ; tests de la suite Java et instrumentés ajoutés avec préférences isolées, CI exacte requise. Pas de SDK/Gradle local, git direct DNS indisponible. Aucun test physique ni certificat durable. Une erreur de stockage peut encore empêcher le diagnostic ; un job accepté ne garantit pas son exécution.

Radar planifié [50562925949](https://github.com/Zanymonkey/Orion/actions/runs/50562925949) réussi le 20 décembre à 01:05 UTC : 4/5 sources, SEC 40, GlobeNewswire 403 délai jusqu'au 20 décembre 21:59:45 UTC respecté ; TWSE indépendant [50313797202](https://github.com/Zanymonkey/Orion/actions/runs/50313797202) réussi le 18 décembre. Six workflows relus, 295 artefacts actifs / 45 535 836 octets au relevé, quota global inaccessible. Licence https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, nouveau fournisseur ou données privées publiées. Candidat code 5 et circuit unique inchangés ; alertes automatiques TWSE brutes désactivées. Suite : vérifier CI main #169 et #170, puis CI de ce candidat, revue et fusion séquentielles ; poursuivre qualification de distribution unique. V1 non livrée.
