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
