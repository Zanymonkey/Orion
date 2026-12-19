# ORION — Surveillance automatique du portefeuille

La surveillance automatique est un objectif, pas un comportement livré.
La V1 sait enregistrer une position à seuils saisis explicitement ; elle ne
possède pas encore de journal natif des exécutions. Une clôture périmée ou
non comparable ne doit jamais provoquer une alerte de position.

## Saisie d’un achat déjà exécuté (après validation de la distribution Android)

1. **Prévisualiser localement** une phrase de saisie : titre tel que saisi,
   quantité, prix unitaire, devise explicite et date/heure avec fuseau.
   Les virgules décimales peuvent être lues sans changer la valeur.
   Ne pas déduire une place de marché d’un ticker seul, ni assimiler
   un signe `$` à une devise ou l’absence de date à la date du jour.
   Marquer les champs manquants ou ambigus et permettre leur correction.
   Annuler ferme l’aperçu sans rien écrire.
2. **Confirmer l’enregistrement d’un fait** seulement lorsque l’identité et
   les champs d’exécution sont confirmés. Afficher « Achat enregistré ·
   surveillance non active ». Distinguer une répétition de la confirmation
   d’un second achat réellement identique. Ce journal, non encore livré,
   doit rester séparé de la position agrégée, sans modifier une position
   déjà suivie. Établir et tester sa sauvegarde chiffrée, sa restauration
   et le traitement des doublons avant de permettre cet enregistrement.
3. **Configurer la surveillance séparément** après vérification de la
   place, du titre, de la devise et des cours comparables, puis validation
   explicite des seuils. Ne jamais inventer un stop ni un objectif. Une
   position suivie doit respecter `0 < stop < entrée < objectif`. Ni un
   aperçu ni un fait enregistré ne peuvent produire un signal, envoyer une
   notification, déclencher un ordre ou apparaître comme position suivie
   dans le widget. Le renforcement, la vente partielle et la liquidation
   relèvent d’une gestion des lots ultérieure.

Aucun modèle en ligne, courtier ou service distant n’est nécessaire à
l’aperçu. Le journal web privé et la sauvegarde Android des positions ne
sont pas des formats interchangeables. Ne pas demander d’export à un
service tiers pour réaliser les tests ; utiliser des données fictives.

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

## Intégrité des positions locales — reprise du 16 décembre 2026

PR 65 fusionnée après revue du SHA exact `d79c5ad1dc27bb1bcd3b29a6f4e8bb935617683c` et [CI Android candidate réussie](https://github.com/Zanymonkey/Orion/actions/runs/49669326674) (API 26/35, widget, continuité et signature jetable). Reprise sur main `c28de20ba8d633aa8bb4c9a213a5e51811fbfde6`. [CI main 49678079300](https://github.com/Zanymonkey/Orion/actions/runs/49678079300) en cours au contrôle ; ne pas relancer.

La lecture d'une position exige que l'identité décodée (place, symbole, devise) corresponde exactement à sa clé de stockage. Un type de préférence inattendu ou une date illisible est traité comme une position indisponible, sans interrompre les autres lectures. Le widget n'attribue pas un stop à un enregistrement corrompu ou dupliqué. Un export de sauvegarde refuse les enregistrements corrompus plutôt que de produire une sauvegarde incomplète ; aucune suppression ni réparation automatique.

Sept contrôles Java locaux sur la méthode exacte de lecture, avec préférences et décodeur simulés ; l'ancienne méthode accepte à tort un alias. Le test instrumenté couvre les préférences Android réelles, la date, la clé discordante, le widget, le refus d'export et la préservation des valeurs. Compilation et CI Android complète requises avant fusion ; aucun test sur téléphone, aucune clé permanente, aucun cours réel supplémentaire. La protection détecte des incohérences, pas une modification cohérente malveillante de toutes les données. Le stockage corrompu n'est pas réparable automatiquement par ce lot.

Aucun nouvel horaire, permission, fournisseur, dépendance, licence de données ou rétention. [Runners publics standard gratuits](https://docs.github.com/en/actions/concepts/billing-and-usage). Au contrôle : 164 artefacts actifs, 19 599 085 octets ; quota global du compte inaccessible. Prochaine reprise : vérifier CI exacte du candidat, puis poursuivre les parcours financiers autorisés et la distribution Android durable. Aucun déclenchement automatique de seuil TWSE.

## 16 décembre — cohérence temporelle de la valorisation locale

Reprise sur main `d98d452affe4cbe4bf91e0dab142fc00894f4b81` : PR 23, 24 et 84 fusionnées, [CI PR 84](https://github.com/Zanymonkey/Orion/actions/runs/49790348455) et [CI main](https://github.com/Zanymonkey/Orion/actions/runs/49794399613) réussies. Six workflows et le cahier des charges relus ; aucun PR ouvert au contrôle.

Un recul de l'horloge pouvait laisser affiché un P/L sur une clôture devenue future alors que le constat de seuil était bloqué. Désormais, une même date de référence (UTC, ou Taipei pour TWSE) gouverne la validité civile, l'observation et le P/L. Une date future ou hors années 1–9999 ne produit ni P/L ni constat et ne peut pas être associée ou restaurée ; un import en attente est recontrôlé au moment d'enregistrer. Les clôtures anciennes valides restent consultables avec leur P/L historique, mais sans constat actuel au-delà de la fenêtre existante. Aucune suppression, réécriture automatique, modification des seuils ni extension de la surveillance TWSE.

11 contrôles Java locaux sur les dates avec fixtures synthétiques, blobs testés `0a2485b721087a27f117655d33a8666449134b76` et `37475a57d53adb4a9bcbe16a6d60e053be09055b`. Tests instrumentés supplémentaires sur le P/L après recul d'horloge et récupération ; compilation intégrée et CI Android complète requises avant fusion. Aucun téléphone physique, clé permanente ou nouveau cours réel testé. Aucun achat, nouvel horaire, permission, dépendance, fournisseur, licence de données ou rétention. [Runners publics standard gratuits](https://docs.github.com/en/actions/concepts/billing-and-usage) ; 195 artefacts actifs, 24 331 648 octets, quota global inaccessible.

Prochaine reprise : vérifier la CI exacte du candidat, puis poursuivre les parcours financiers avec données autorisées et la distribution Android durable. Les alertes automatiques TWSE sur clôtures brutes restent désactivées. Git direct indisponible dans cet environnement ; connecteur GitHub utilisé.


### 17 décembre 2026 — cohérence des positions existantes (candidat)

Les deux clés pilotes XTAI:2330 et XTAI:2317 exigent TWD pour une nouvelle position ou association. Une ancienne position incompatible reste lisible, modifiable, exportable et restaurable sans conversion ni suppression implicite ; son P/L et ses constats de seuil sont bloqués, y compris dans le widget. Corriger volontairement l'identité et les montants à partir des documents d'exécution, sans renommer automatiquement une position ni présumer d'un taux de change. Les autres clés ne sont pas assimilées aux pilotes (NYSE:TSM reste distincte). Aucune surveillance ou notification de position n'est activée ; notamment aucune alerte automatique sur clôtures TWSE brutes. Contrôles sur données fictives, CI Android complète requise.


### 17 décembre — préparer une position depuis la recherche (candidat)

Les deux cotations TWD vérifiées proposent un accès explicite au formulaire de position depuis la recherche hors ligne ou une clé de registre non ambiguë. Une position existante de même titre et devise est chargée ; à défaut seuls le titre et la devise sont renseignés. Les montants et seuils restent à saisir volontairement. L’ouverture n’écrit rien, n’associe aucun cours et ne déclenche aucune surveillance. La lecture de cours et l’import d’historique restent séparés. Aucune extension de l’association officielle 11549 (toujours limitée à 2330) ni des alertes automatiques. Tests instrumentés synthétiques requis avant fusion.


## 18 décembre — estimation indicative PWA (candidat)

Dans Analyse, importer un historique privé JSON autorisé (15 à 20 000 séances), puis confirmer la comparabilité. Uniquement les groupes positifs et cohérents du journal dont le libellé exact `PLACE:TICKER` et la devise correspondent. Le fichier doit déclarer `adjusted: false` et `price_basis: "raw"` ; une déclaration ne certifie pas la source ni les unités. Tous les historiques XTAI/TWSE sont exclus, y compris si une autre source est déclarée. Aucune correspondance par nom, changement de devise ou rapprochement de compte. Les groupes avec date de transaction non canonique UTC (avec ou sans .000), ou transaction à partir du début de la date UTC de la clôture, sont exclus. Une clôture future ou datant de plus de 168 heures à partir du début de sa date UTC est refusée. Le contrôle UTC est conservateur, pas un calendrier de marché ni une preuve de couverture des opérations sur titres. Le journal entier doit être valide. Le résultat est une multiplication décimale des représentations déjà stockées, par groupe, sans agrégation de devises, prix de revient, P/L, sauvegarde, réseau, seuil, notification ni ordre. Confirmer l'identité, la devise, les unités et les opérations sur titres ; ne pas utiliser ce résultat comme valorisation certifiée. Recalcul manuel après actualisation ; aucune persistance de la confirmation. Données locales non chiffrées, pas de test sur navigateur physique.


## 18 décembre — association Android à usage unique (candidat)

Une association de clôture importée est consommée après une écriture réussie ; le bouton Modifier charge la position existante et annule une association encore en attente, avec message explicite. Une erreur d'enregistrement conserve la demande pour correction. L'état consommé est conservé dans l'état d'activité lors d'une recréation Android. Les modifications ordinaires suivantes ne réappliquent pas une ancienne clôture de la même séance. Aucun changement de seuil, de devise, de source, de permission, de stockage ou de politique de notification. Tests instrumentés synthétiques de répétition et d'annulation ajoutés ; CI Android requise. La recréation n'a pas de test instrumenté spécifique dans ce lot.


## 19 décembre — flux historiques PWA (candidat)

Reprise main `d259f6cdbb91a7c29cdd39dbec7b1adc39f2d56f`, aucune PR ouverte ; CI main #159 [50495841708](https://github.com/Zanymonkey/Orion/actions/runs/50495841708) réussie. Dans Risque, calcul local exact des achats moins ventes à partir des représentations décimales déjà stockées, isolé par devise et sans somme multidevise. Le signe positif correspond aux achats nets, négatif aux ventes nettes. Les résultats restent des chaînes décimales, sans débordement ou sous-flux du produit flottant. Toute transaction invalide suspend le calcul entier ; aucune correction automatique des données ni restauration de précision déjà perdue à la saisie. Hors frais, opérations sur titres, prix de revient, P/L et valorisation. Aucune alerte ni modification de la distribution Android code 5. Cache PWA v27 ; tests synthétiques du module et CI exacte requise avant fusion, aucun navigateur réel ni téléphone physique testé. Six workflows inspectés, 286 artefacts actifs / 44 014 346 octets, quota global inaccessible. Licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, nouveau fournisseur ni données privées publiées. Suite : vérifier CI exacte et déploiement, puis poursuivre intégration financière et données autorisées. Signature durable et essai physique distincts ; V1 non livrée.


## 19 décembre — précision des nouvelles saisies PWA (candidat)

Reprise main `61af362df74f46ee663276d64681e36dedf7d8b5`, PR 160 fusionnée après revue du SHA `f4bbd328232fa11c012b183164e70d273e0a9b83` et [CI exacte 50502048810](https://github.com/Zanymonkey/Orion/actions/runs/50502048810) réussie. CI main [50507283032](https://github.com/Zanymonkey/Orion/actions/runs/50507283032) en cours au relevé, pas de relance. Les saisies quantité/prix dans Portefeuille et l'Assistant local refusent les valeurs dont la représentation décimale serait modifiée par Number, zéro et formats invalides. Le schéma numérique, données existantes et calculs restent inchangés ; aucune restauration de précision passée. Contrôle de la chaîne reçue par JS, pas de la normalisation préalable du navigateur. Private portfolio: 157 checks passed ; quatre contrôles des gestionnaires de saisie avec DOM simulé, quatre contrôles cache v28. Aucun achat, permission, dépendance, horaire, nouveau fournisseur ni données privées publiées. Six workflows inspectés, 286 artefacts actifs / 44 014 346 octets ; quota global inaccessible. Licence https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. CI exacte requise ; aucun navigateur réel ni téléphone physique testé. Code Android 5 et circuit unique inchangés ; signature durable distincte. Aucune alerte automatique TWSE brute. Suite : vérifier CI exacte et déploiement, puis renforcer parcours locaux et sources autorisées. V1 non livrée.


## 19 décembre — assistant de saisie explicite (candidat)

Reprise main `f8eb412f5b105c37143e6941086ad42485c6a106` après fusion #161 (CI candidate 50507469813 et CI main 50514290580 réussies). L’Assistant PWA accepte une seule transaction du jour, avec format complet, devise explicite et heure locale valide ; refus des phrases partielles, négations, historiques et saisies ambiguës. Les autres cas passent par le Portefeuille. Modifier le texte invalide la confirmation précédente. Format de stockage inchangé ; ni IA ni ordre. Private portfolio: 177 checks passed ; trois contrôles DOM simulé, syntaxe JS et cohérence cache v29. CI exacte requise ; aucun navigateur réel ni téléphone physique testé. Six workflows inspectés, 286 artefacts actifs / 44 114 569 octets, quota global inaccessible. Licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, nouveau fournisseur ni données privées publiées. Candidat Android code 5 et circuit unique inchangés, signature durable distincte. Aucune alerte automatique TWSE brute. Suite : vérifier CI exacte et déploiement, puis renforcer parcours locaux et données autorisées. V1 non livrée.

Revue complémentaire : trois ambiguïtés supplémentaires reproduites (groupement décimal de quantité et deux actifs dans une phrase) puis refusées. Suite synthétique : Private portfolio: 180 checks passed. Vérifier la CI du nouveau SHA, pas celle du premier commit.
