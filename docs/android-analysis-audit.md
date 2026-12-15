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
