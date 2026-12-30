# Android — distinguer la collecte hébergée de la réception locale

Le contrôle `checked_at` du bulletin public, la dernière collecte réussie par
source et la réception sur le téléphone ne sont pas interchangeables. Le dernier
horodatage de réception validée de la santé du radar est conservé dans le cache
privé existant, atomiquement avec le contrôle hébergé. Un téléchargement
réussi d’un bulletin ancien ne renouvelle aucune donnée ni aucun signal. Une
panne conserve les deux dates, et une annulation ne confirme pas une réception.
Un ancien cache sans date de réception ou une horloge incohérente indique
« inconnue ». La réception de la santé ne prouve pas l'acceptation des titres,
dont les erreurs restent séparées.

Le widget et l’écran Radar distinguent ces deux dates. La fenêtre de fraîcheur
de trois heures et les critères de notification restent inchangés. Aucun
nouvel accès réseau, source, permission, dépendance, horaire ni publication de
données privées. Ce changement est destiné à une mise à jour ultérieure, pas
au paquet code 7 figé.

## Vérification

Les contrôles synthétiques Java couvrent les dates manquantes, incohérentes et
périmées. Le parcours instrumenté existant utilise le point d'entrée réel du
JobService avec des réponses injectées : même bulletin ancien, panne et reprise,
conservation du contrôle initial et affichage widget. CI Android complète
API 26/35 requise avant intégration ; pas de test physique ni de signature
durable revendiqués.

Le 30 décembre 2026, les démarrages planifiés du Radar observés à 01:53,
09:25 et 17:42 UTC montrent deux intervalles d'environ 7 h 32 et 8 h 17,
malgré le cron horaire. Voir
[52658278623](https://github.com/Zanymonkey/Orion/actions/runs/52658278623),
[52720856255](https://github.com/Zanymonkey/Orion/actions/runs/52720856255) et
[52805010848](https://github.com/Zanymonkey/Orion/actions/runs/52805010848).
Cela mesure l'hébergement, pas la fréquence effective de synchronisation des
téléphones, qui dépend notamment du réseau et de JobScheduler.
