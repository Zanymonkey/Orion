# Volet Stratégies : résumé local facultatif

Après import d’un historique OHLC autorisé dans Analyse technique locale,
le bouton « Afficher le résumé de cette analyse dans le widget » permet de
confirmer explicitement l’affichage du dernier calcul. Une série déclarée
ajustée, au moins 60 séances et une clôture datée de 0 à 7 jours (UTC) sont
requises. Le statut reprend le même calcul que le rapport, sans nouveau
signal ni recommandation. Il s’agit d’un instantané, pas d’une veille.

Seuls la date de clôture et un code de statut sont conservés dans les
préférences privées du widget. Aucun titre, prix, montant, fichier, source
ou identifiant. Le résumé est absent par défaut. Toute personne accédant
à l’écran d’accueil peut voir la date et le statut après confirmation.
Le bouton « Masquer le résumé Stratégies du widget » fonctionne même
sans import. Un nouvel import ne remplace pas le résumé sans confirmation.
Au prochain rendu après expiration, seul le libellé périmé et la date
subsistent. Le stockage n’est pas une synchronisation et n’entre pas
dans la sauvegarde chiffrée des positions. Aucun réseau ni permission
supplémentaire, aucun nouvel horaire et aucun service payant.

## Vérification du 14 décembre 2026

Base : main 1f71c9ff, CI Android 49348471524 réussie ; PR 2 déjà fusionnée
(CI 49280575312 réussie), 47 commits d’avance sur sa branche.
15 contrôles Java autonomes ont été exécutés localement sur la logique
du résumé. La CI ajoute ces contrôles ainsi que la vérification des
RemoteViews, du défaut privé, de la péremption et du retrait sur API 26/35.
Le nouveau lot reste candidat jusqu’à réussite de la CI ; pas de test
physique ni de validation du parcours complet de sélection de fichier.
Les données sont des fixtures, non des cotations.

Reprise : vérifier le commit et la CI du candidat avant fusion, puis
développer l’actualisation privée avec consentement révocable. La
couverture des opérations sur titres reste indispensable avant toute
notification de seuil TWSE automatique (voir twse-quotes.md).
Aucune surveillance automatique ni contournement de ce garde-fou.

### Reprise d’une lecture interrompue

Pendant l’import OHLC, « Annuler l’import » rend la main sans modifier
le résumé précédemment partagé. Après 15 secondes, l’écran rend aussi
la main et propose de réessayer avec un fichier local. Ce délai concerne
l’interface : un fournisseur de documents peut continuer une lecture
bloquée malgré l’interruption demandée. Deux lectures au maximum
peuvent occuper un worker dans le processus, sans file d’attente. Si
elles sont encore bloquées, l’app refuse une nouvelle lecture plutôt
que d’accumuler des tâches. Une réponse tardive ne peut pas remplacer
le résultat du nouvel import ni réactiver un ancien consentement.


## 16 décembre — isolation des réglages et des caches du widget

PR 70 fusionnée sur main `98c88a0bf27cef77c91872c6db5ba78c16a39f1b` après revue de son SHA et succès des CI [Android](https://github.com/Zanymonkey/Orion/actions/runs/49714139909) et [Python](https://github.com/Zanymonkey/Orion/actions/runs/49714139874). Aucun autre PR ouvert au contrôle.

Le widget et l'écran de configuration refusent un consentement portefeuille de type incorrect, et masquent un résumé Stratégies non textuel. Un masque de volets présent mais invalide ne sélectionne que le radar jusqu'à modification explicite ; l'absence de réglage conserve le défaut initial (tous les volets). Une page sélectionnée de type incorrect revient au premier volet autorisé. Les erreurs des flux publics ne sont plus lues par les volets privés ou Assistant ; un type de cache inattendu ne doit pas faire tomber le widget. Aucun changement de confidentialité par défaut, aucune réparation ni suppression automatique.

82 contrôles Java locaux sur les réglages (constante ALL_PAGES simulée à sa valeur exacte) ; tests instrumentés de corruption et isolation ajoutés au parcours existant. CI Android complète requise avant fusion ; intégration Android non exécutée localement. Le contrôle ne répare pas les caches corrompus et ne garantit pas la résilience de toutes les lectures de préférences dans les autres écrans. Aucun téléphone physique, certificat permanent ou nouveau cours réel testé. Aucun achat, nouvelle source, permission, dépendance, horaire ou rétention. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; quota global inaccessible. Suite : vérifier la CI exacte du candidat, puis poursuivre les parcours financiers intégrés et la distribution Android durable ; aucune alerte automatique sur clôtures TWSE brutes.


### 21 décembre — fraîcheur du consentement Stratégies (candidat main)

Reprise sur main `d77e1c8f5a4c425970e26d2ccd23f46f21fb2be0`, PR #204 déjà fusionnée. CI push [50863137164](https://github.com/Zanymonkey/Orion/actions/runs/50863137164) et main [50867617490](https://github.com/Zanymonkey/Orion/actions/runs/50867617490) réussies, étapes API 26/35, widget, signature jetable et mise à jour vérifiées. Aucun PR ouvert au relevé.

L'écran indique la date UTC du calcul et son caractère instantané. Le consentement au partage du résumé Stratégies revalide la date de clôture à la reprise de l'écran, à la fin de l'import, à l'ouverture du dialogue et à la confirmation : un ancien écran ou dialogue ne peut pas publier un résumé devenu trop ancien, futur ou invalide. Le résumé précédemment consenti n'est pas modifié par ce refus. Même fenêtre de 7 jours, aucune modification des calculs ni du stockage ; pas de recalcul automatique d'un rapport déjà affiché. 11 contrôles Java synthétiques exécutés sur copie du blob exact du validateur (Java 17) ; régression intégrée à la suite et contrôles Android de l'écran ajoutés. CI Android complète requise. Git direct DNS indisponible, Gradle/ADB absents, aucun téléphone physique testé.

Six workflows relus, 308 artefacts recensés, quota global inaccessible ; licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, fournisseur ou donnée privée ajouté. Radar 21 décembre 17:00 UTC, 256 entrées, 4/5 sources, SEC 40, TWSE 18415 valide, pause GlobeNewswire jusqu'à 22:29:48 UTC respectée ; dernier Radar planifié 50766623233 et TWSE indépendant 50854059808 réussis, cadence irrégulière.

Candidat code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intact, [CI 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie et étapes vérifiées. Aucune release GitHub ni nouvelle preuve accessible de signature durable ni essai physique ; poste privé approuvé indispensable pour signature locale, jamais de clé ni mot de passe transmis. Pas de dossier concurrent. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du candidat, puis poursuivre les parcours financiers locaux et la disponibilité des sources. V1 non livrée.


### 27 décembre — diagnostic du vrai widget Android (candidat main)

Reprise main `8d8c94bf17384bd3b3b4ba942bb75aee87b5e06d`, #240 seule PR ouverte ; son diff est limité à l'analyse et son audit. [CI push 52020752502](https://github.com/Zanymonkey/Orion/actions/runs/52020752502) tentative 1 échouée sur API 35 après un clic réel du volet suivant : le launcher n'affichait pas le titre Portefeuille dans le délai existant. Compilation, lint, parité, signature jetable, runtime et mise à jour réussis ; API 26 non exécutée. [CI Android main 52020630841](https://github.com/Zanymonkey/Orion/actions/runs/52020630841) verte aux deux API. La tentative 2 du même SHA #240 a été relancée une seule fois après contrôle de l'échec, sans changement de branche ; résultat encore inconnu au relevé.

Ce candidat distinct de main ajoute au test instrumenté un relevé de la sélection et des masques avant/après le clic unique en cas d'échec, et vérifie que le titre Portefeuille visible correspond à la sélection persistée. Aucune répétition du clic, aucun délai augmenté, aucune assertion existante supprimée, aucun contenu de portefeuille ni donnée privée journalisé. Aucun changement de production. Vérification statique du remplacement exact et unique ; compilation Android et exécution réelle sur émulateurs API 26/35 restent requises. Une instabilité du launcher est plausible mais non démontrée ; le diagnostic distingue notamment un état local non avancé d'un rendu non visible, sans prouver seul la cause.

Six workflows relus, permissions push vérifiées, 163 artefacts actifs / 44 632 481 octets sur deux pages ; quota global inaccessible. Runners standard publics gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; licences https://data.gov.tw/en/datasets/11549, https://data.gov.tw/en/datasets/18415 et https://data.gov.tw/en/datasets/18418 revérifiées. Radar planifié 52014847230 et TWSE 51804263497 réussis ; 500 titres, 4/5 sources, SEC 40, TWSE 18415 et TPEX 18418 valides, pause GlobeNewswire jusqu'au 27/12 15:00 UTC respectée. Aucun achat, permission, dépendance, horaire, rétention ni source ajouté.

Code 6 distribution `73175a65cc78af1fb262879b4c39546b67416c4a` intact ; [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie. Aucune release GitHub ni nouvelle preuve accessible de signature durable ; signature locale sur poste privé approuvé sous garde du propriétaire puis essai physique restent distincts et nécessaires. Aucun dossier concurrent. Aucun test physique revendiqué ; alertes automatiques TWSE brutes désactivées. Suite : vérifier séparément les CI exactes de #240 et de ce diagnostic, ne fusionner qu'après revue du diff, des conflits et CI verte, puis diagnostiquer toute récidive du widget. V1 non livrée.

### 27 décembre — ordre des rendus du widget (candidat main)

Reprise sur main `483e44019708c9093248ad680c6681703773856a`. [CI main 52034655931](https://github.com/Zanymonkey/Orion/actions/runs/52034655931) verte : lint, parité, signature jetable, API 35/26, widget et continuité. [PR #242](https://github.com/Zanymonkey/Orion/pull/242) non fusionnée : [CI push 52034758650](https://github.com/Zanymonkey/Orion/actions/runs/52034758650) échoue au vrai clic du widget API 35, API 26 non exécutée. Le journal indique sélection 0→1 enregistrée, masque 63 inchangé, un widget lié, mais volet Portefeuille non observé. La cause exacte côté lanceur reste non prouvée.

Une course plausible est identifiée dans le code : PublicFeedJob appelle renderAll depuis un worker, avec une sélection capturée avant le clic ; le rendu du lot peut alors écraser le nouveau volet. Le rendu du lot et l'avancement du volet (lecture, écriture, rendu) sont maintenant sérialisés par le même moniteur de classe. Pas de modification des délais ni des assertions du vrai test launcher, ni de la sélection, du cache, des consentements ou des permissions. Le moniteur ne couvre pas le réseau, mais peut retarder un clic pendant un rendu local. Vérification statique des deux remplacements uniques et du maintien de la persistance avant rendu ; CI Android exacte requise, aucune compilation Android locale ni preuve de résolution du launcher à ce stade. Branche distincte de #242.

Six workflows relus. Radar planifié [52038997034](https://github.com/Zanymonkey/Orion/actions/runs/52038997034) réussi avec collecte et publication : contrôle 27/12 01:36:57 UTC, 500 titres, 4/5 sources, SEC 40, TWSE 18415 valide (0 entrée), TPEx 18418 valide (4 codes). GlobeNewswire 403, délai jusqu'à 15:00:19 UTC respecté. TWSE indépendant [51804263497](https://github.com/Zanymonkey/Orion/actions/runs/51804263497) réussi. Cadence irrégulière ; quota global inaccessible. Gratuité des runners standard publics https://docs.github.com/en/actions/concepts/billing-and-usage et licences https://data.gov.tw/en/datasets/11549, https://data.gov.tw/en/datasets/18415, https://data.gov.tw/en/datasets/18418 revérifiées. Aucun nouvel achat, horaire, permission, dépendance ou source.

Distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intacte, [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie aux deux API ; releases publiques vides. Aucune preuve nouvelle de signature durable, poste privé approuvé ou test physique accessible. Signature locale sous garde du propriétaire puis essai physique nécessaires ; jamais de transmission de clé ou mot de passe, aucun dossier concurrent ni réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du correctif et main ; réévaluer #242 sur base corrigée sans ignorer son échec ; poursuivre distribution séparément. V1 non livrée.
