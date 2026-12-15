# ORION — Surveillance automatique du portefeuille

Tout achat confirmé, manuel ou importé, déclenche automatiquement une surveillance persistante de l'actif identifié par ticker, marché et ISIN si disponible. Les achats supplémentaires actualisent quantité, prix de revient et exposition; les ventes partielles réduisent la position; une liquidation complète clôt la surveillance de position, avec possibilité de conserver une watchlist distincte.

## Analyse et alertes
Surveiller cours horodatés, seuils, résultats, fondamentaux, annonces, concurrents, clients, fournisseurs, macro et géopolitique. Réévaluer la thèse et la stratégie à chaque événement matériel. Signaux: renforcer, conserver, surveillance renforcée, alléger, envisager une sortie. Ne jamais renforcer sur une baisse seule: vérifier thèse, valorisation, liquidité, concentration, corrélations, budget de risque et scénario défavorable. Fournir motifs, sources, date, niveaux conditionnels, incertitudes et invalidation; aucune transaction automatique. Ne pas inventer de prix. Stop non garanti. Dédupliquer les alertes et journaliser les révisions.

## Confidentialité et fonctionnement
Les positions, quantités, prix de revient et alertes personnalisées restent privées. Aucun portefeuille ni identifiant personnel dans GitHub public. Une surveillance personnalisée Mac éteint nécessite un stockage et un traitement privés authentifiés, à valider dans les quotas gratuits. Les alertes publiques peuvent être partagées séparément. Widget natif avec option de masquer les montants. Notifications selon permissions OS. 

## Critères de validation
Tester achat, renforcement, vente partielle, liquidation, import dupliqué, ambiguïté ticker, données périmées, franchissement de seuil, invalidation fondamentale et confidentialité multi-appareils. Afficher explicitement les données manquantes. Statut: spécification uniquement; moteur et synchronisation non implémentés.
### Bases de prix dans les imports OHLC Android

Un historique ajusté reste utilisable pour l’analyse et le backtest, mais
sa dernière clôture ne peut pas être associée à une position. L’association
exige une clôture brute documentée par le fournisseur. Pour un CSV, cocher
explicitement la case « clôture brute » ; laisser les deux cases décochées
si la base est inconnue. Pour un JSON, le fichier doit indiquer à la fois
`"adjusted": false` et `"price_basis": "raw"`. Un ancien `adjusted: false`
seul ne suffit pas : certains convertisseurs l’émettaient par défaut.

Les positions, quantités, seuils et marques existantes restent enregistrés.
Une ancienne clôture importée sans base attestée conserve sa provenance
pour consultation, mais ne produit ni P/L ni observation de seuil, y compris
dans le widget. Associer une clôture brute compatible pour rétablir les
comparaisons. Le parcours des clôtures officielles TWSE reste distinct et
ses restrictions propres continuent de s’appliquer.
