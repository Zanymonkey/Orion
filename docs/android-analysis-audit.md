# Vérifier une analyse Android

Dans l’écran d’analyse, le bouton **Vérifier cette analyse** ouvre une
explication facultative, repliée après chaque import. Aucun onglet
supplémentaire, aucun accès au réseau, et rien de plus dans le widget.
Le bouton disparaît dès qu'une autre lecture démarre ; une lecture
annulée, refusée ou interrompue ne lègue pas une explication à un autre
fichier.

Le panneau distingue un historique non déclaré ajusté, une clôture
future ou trop ancienne, et les critères techniques non satisfaits.
Pour un candidat récent, il montre le support, la résistance, l’ATR et
les nombres du plan calculé par le moteur Java. Le filtre de fraîcheur,
les prix affichés, les règles de stratégie, de backtest et de portefeuille
ne changent pas. Une ancienne série ajustée peut toujours servir à un
backtest historique.

Le SHA-256 est l’empreinte des octets lus. Il n’atteste ni la source ni
l’ajustement des cours. Aucune prédiction supplémentaire, aucun ordre
et aucune validation de provenance ne sont ajoutés.

Contrôles prévus dans la CI existante : parité avec Python, raisons et
formules sur fixtures synthétiques, audit replié à l’ouverture,
effacement lors d’une lecture abandonnée et reprise après interruption.

## 16 décembre — sécurité numérique de l'analyse et du backtest

Reprise depuis main `55a53bcdec7c264850b15a1aebaf04b635d70326`. PR 69 intégrée après revue du SHA exact et succès de la [CI 49705630745](https://github.com/Zanymonkey/Orion/actions/runs/49705630745) (API 26 et 35, publication de l'APK debug). CI main précédente 49705342386 verte. Aucun autre PR ouvert lors du contrôle.

Des OHLC positifs et finis ne garantissent pas des calculs finis. Les moteurs Java et Python refusent désormais explicitement les débordements de moyennes mobiles et du lissage de Wilder, ainsi que des résultats non finis du dimensionnement, du backtest et du benchmark. Le moteur Java conserve NaN pour une moyenne indisponible faute de séances, et l'écran d'analyse traite déjà IllegalArgumentException comme un refus. Le moteur Python refuse aussi un capital non fini. Les formules usuelles et les filtres de fraîcheur et de provenance restent inchangés. Cette protection est un contrôle des calculs, pas une validation des prix, de la précision flottante ou de toutes les valeurs extrêmes ; les deux moteurs ne sont pas déclarés strictement équivalents hors de leur plage numérique usuelle. Aucun ordre ni nouvelle alerte.

Six scénarios Java et cinq tests Python synthétiques exécutés localement ; le défaut Java et cinq échecs Python reproduits avec les versions précédentes. Les nouveaux tests sont intégrés aux workflows existants. La parité usuelle et les tests Android complets restent à confirmer en CI avant fusion. Aucun essai physique, certificat permanent ou cours réel nouveau. Les six workflows ont été lus ; aucun nouvel horaire, droit, permission, dépendance, fournisseur ou rétention. Les runners publics standard restent gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; 171 artefacts actifs, 20 677 883 octets, quota global inaccessible. Suite : vérifier les deux CI sur le SHA candidat, puis poursuivre les parcours d'analyse et de suivi intégrés, la collecte autorisée et la distribution Android durable. Aucun automatisme de position sur clôtures TWSE brutes.
