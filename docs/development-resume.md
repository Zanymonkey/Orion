# Reprise du jalon Android ORION

Ce dépôt est public : aucun portefeuille, export de cours tiers, identifiant ni donnée personnelle ne doit y être ajouté.

1. Lire les branches distantes, les PR ouvertes et les exécutions Android avant de reprendre. La branche de travail `orion/android-public-alerts` isole notifications, fraîcheur du widget et conversion CSV de `codex/android-portfolio-widget`, qui reste distincte. Ne pas travailler sur la même branche simultanément ni forcer ses références.
2. Examiner le dernier commit et son exécution **Android APK**. En cas d’échec, corriger la cause et relancer par une modification testée dans la branche, sans désactiver les tests. Ne pas annoncer une validation sur téléphone à partir de l’émulateur.
3. Quand la CI est verte, comparer de nouveau avec `main`, résoudre tout conflit sur la branche et valider le widget et les notifications sur un appareil Android. Préserver la permission explicite et le réglage privé par défaut.
4. Continuer les cours quotidiens seulement avec droits d’usage vérifiés. Le convertisseur lit déjà des fichiers privés autorisés sans stockage public ; il ne constitue pas un flux temps réel. Préférer un import CSV intégré à Android avant d’ajouter des fournisseurs non validés.

Une session suivante peut repartir des commits et des résultats de CI. Ce fichier ne lance aucun agent, ne change aucun horaire et ne nécessite ni abonnement supplémentaire ni service payant.

## État après intégration du 14 décembre 2026

Les PR 2 (notifications et OHLC), 3 (clôtures TWSE), 4 (résumé portefeuille)
et 5 (collecte de contrôle) sont fusionnées. Le [build Android de main
49288144081](https://github.com/Zanymonkey/Orion/actions/runs/49288144081)
correspond au commit `a9f09a2` et réunit ces fonctions. La collecte TWSE
automatisée ne publie pas les prix ; l’archivage durable reste privé.

Reprendre ensuite la validation physique et l’intégration des cours
autorisés avec le moteur, sans confondre prix affichés, données ajustées
pour le backtest et observations locales. Les APK CI utilisent une
signature de débogage qui peut varier entre builds. Une signature de
distribution stable exige un stockage privé approuvé de la clé ; ne pas
mettre de clé dans le dépôt. Les versions natives iPhone, Mac et Windows
restent distinctes de la PWA actuelle.

## 14 décembre — reprise après PR 13 et 14

Les PR [13](https://github.com/Zanymonkey/Orion/pull/13) et [14](https://github.com/Zanymonkey/Orion/pull/14) sont fusionnées. Le [build 49322098723](https://github.com/Zanymonkey/Orion/actions/runs/49322098723), commit `d2132f4581ca5bfc2e1a563d6ede2f20bf34d069`, a réussi la compilation, la vérification de signature et les tests instrumentés API 35 (notification locale, widget, association et continuité de mise à jour compatible). Le [ZIP de débogage](https://github.com/Zanymonkey/Orion/actions/runs/49322098723/artifacts/16771911627) expire le 21 décembre 2026 à 15:29 UTC. La clôture de secours reste en lecture seule. La collecte automatique de positions et le téléphone physique restent à valider.

Lot candidat distinct : état effectif des notifications (consentement, permission Android, canal et planification), suppression de l’avis actif à la désactivation, contrôles instrumentés supplémentaires. 27 contrôles Java de politique réussis localement, CI Android du candidat à vérifier avant fusion. Aucun horaire ni permission supplémentaire, aucune donnée tierce. Étape suivante : contrôler cette CI, puis poursuivre la surveillance locale sur une source dont identité, devise, base de prix et fraîcheur sont confirmées. Ne pas modifier la branche historique ni dupliquer les chantiers en cours.

## 14 décembre — reprise après PR 17

La PR 2 est fusionnée, sa CI 49280575312 est verte et main contient ses
commits. PR 15, 16 et 17 intégrées ; le [build main 49334734625](https://github.com/Zanymonkey/Orion/actions/runs/49334734625)
du commit `ca5d6338f048a39cd96b5da9a48c33753638fa38` a réussi l'installation,
le widget et la mise à jour compatible sur API 35, et le test Android 8
API 26. [APK de test](https://github.com/Zanymonkey/Orion/actions/runs/49334734625/artifacts/16779028184)
(expiration 21 décembre 16:27 UTC). Aucun test sur téléphone physique.

Lot candidat : actualisation directe et explicite d'une clôture TWSE déjà
associée, avec vérification d'identité, date et snapshot avant écriture.
12 tests Java locaux réussis ; CI Android du nouveau lot à vérifier avant
intégration. Pas de nouveau fournisseur ni horaire. Ne pas confondre ce
parcours manuel avec une surveillance automatique ; poursuivre ensuite
l'opt-in de surveillance, le traitement des opérations sur titres et les
notifications privées. Runners Linux standard du dépôt public, rétention
existante, quotas du compte non accessibles.
