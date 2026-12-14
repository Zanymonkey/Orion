# Reprise du jalon Android ORION

Ce dépôt est public : aucun portefeuille, export de cours tiers, identifiant ni donnée personnelle ne doit y être ajouté.

1. Lire les branches distantes, les PR ouvertes et les exécutions Android avant de reprendre. La branche de travail `orion/android-public-alerts` isole notifications, fraîcheur du widget et conversion CSV de `codex/android-portfolio-widget`, qui reste distincte. Ne pas travailler sur la même branche simultanément ni forcer ses références.
2. Examiner le dernier commit et son exécution **Android APK**. En cas d’échec, corriger la cause et relancer par une modification testée dans la branche, sans désactiver les tests. Ne pas annoncer une validation sur téléphone à partir de l’émulateur.
3. Quand la CI est verte, comparer de nouveau avec `main`, résoudre tout conflit sur la branche et valider le widget et les notifications sur un appareil Android. Préserver la permission explicite et le réglage privé par défaut.
4. Continuer les cours quotidiens seulement avec droits d’usage vérifiés. Le convertisseur lit déjà des fichiers privés autorisés sans stockage public ; il ne constitue pas un flux temps réel. Préférer un import CSV intégré à Android avant d’ajouter des fournisseurs non validés.

Une session suivante peut repartir des commits et des résultats de CI. Ce fichier ne lance aucun agent, ne change aucun horaire et ne nécessite ni abonnement supplémentaire ni service payant.
