# Sauvegarde chiffrée des positions Android

Dans **Gérer les positions locales**, ouvrir **Sauvegarde chiffrée des
positions**. Pour exporter, saisir et confirmer une phrase secrète d’au
moins douze caractères, puis choisir où enregistrer le fichier
`ORION-positions.orionb`. ORION ne transmet ni le fichier ni la phrase
secrète. Si tu choisis un fournisseur de stockage dans le sélecteur
Android, ce fournisseur reçoit uniquement le fichier chiffré. Conserve
le fichier et la phrase séparément : il n’existe pas de récupération
de phrase secrète.

Pour contrôler une copie déjà enregistrée, choisir **Vérifier une
sauvegarde sans restauration**, sélectionner le fichier et saisir la même
phrase. ORION authentifie et déchiffre le fichier, valide son format et
indique le nombre de positions lisibles, sans en ajouter ni en modifier.
Cette vérification ne remplace pas un essai de restauration sur une
installation de test et ne confirme pas la disponibilité future du fichier.

Pour restaurer, sélectionner le fichier et saisir la même phrase. ORION
vérifie l’intégrité du fichier et le format des positions avant de demander
confirmation. Il ajoute uniquement les positions manquantes : une position
déjà présente, identifiée par son titre et sa devise, n’est jamais modifiée.
Les clôtures associées et leur provenance sont restaurées, pas les réglages
du widget ni le contenu des fichiers OHLC d’origine.

La sauvegarde utilise AES-256-GCM et PBKDF2-HMAC-SHA-256 (600 000
itérations), avec sel et nonce aléatoires renouvelés à chaque export.
Ce lot ne contourne pas la vérification de signature Android. **Une
ancienne installation dépourvue de cet écran ne peut pas être récupérée
par une nouvelle version signée avec un autre certificat.** Ne
désinstalle pas l’ancienne application dans ce cas.
