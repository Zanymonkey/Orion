# État détaillé des sources du radar (Android)

Dans l'écran principal, sous le résumé Radar public, ORION affiche le dernier contrôle et, pour chaque source, son état lors de ce contrôle et la date de sa dernière réussite. Une date de réussite vieille de plus de trois heures est signalée comme périmée ; il s'agit d'une heuristique de collecte et non d'une garantie de fraîcheur des articles. Un échec conserve la date de réussite connue, sans prétendre qu'aucune nouvelle n'est parue. Un ancien cache sans détail indique explicitement que le détail est indisponible.

La même requête et le même cache privé Android servent au widget et à l'écran. Seules les métadonnées publiques de santé sont ajoutées au cache (nom, état, date) ; aucun article ni portefeuille n'est copié. La date de contrôle et le détail sont écrits ensemble après validation. Aucun fournisseur, droit de redistribution, permission, dépendance, horaire ou service n'est ajouté. Le widget compact conserve son résumé existant.

14 décembre 2026 : 14 contrôles Java autonomes réussis sur données fictives ; tests de cache et d'interface ajoutés à la CI API 26/35, à confirmer. Base : 578f804bf65862f23ab3798a521219bb079366be, CI Android [49397685376](https://github.com/Zanymonkey/Orion/actions/runs/49397685376) verte après PR 26 et répétition de signature avec clé jetable. Aucun essai physique ni signature de distribution durable.

Reprise : vérifier le SHA exact de la branche et sa CI avant fusion. Les opérations sur titres TWSE et la couverture mondiale restent incomplètes ; pas d'alerte automatique de position à partir de clôtures brutes. La garde de clé privée et l'essai sur téléphone restent séparés.
