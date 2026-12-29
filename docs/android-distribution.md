# Vérifier un APK ORION avant sa distribution

> **20 décembre 2026 — arrêt des anciens candidats.** Les codes 3, 4 et 5 sont retirés : ne pas installer, conseiller, reconstruire pour distribution, signer ni remettre. Le code 4 peut réappliquer une clôture après une correction de même séance ; le code 5 pouvait transmettre une recherche ordinaire à Wikidata sans consentement explicite. Le seul candidat de reprise est le code 6, SHA `73175a65cc78af1fb262879b4c39546b67416c4a` sur `orion/v1-candidate-6`, intégrant #138 et #181, [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie. Le dossier privé existant est le seul circuit : ne pas reconstruire ni créer de doublon. Aucune signature durable ni installation physique confirmée. Ne jamais désinstaller une installation contenant des données sans export chiffré vérifié. Les sections historiques ne constituent pas une autorisation de diffusion.

ORION peut être distribué sous forme d’APK signé sans compte ChatGPT,
sans Dot et sans Google Play. Ne pas utiliser les APK de débogage de
GitHub Actions comme canal de mises à jour. La signature de distribution
doit rester sous le contrôle du mainteneur et être sauvegardée hors du
dépôt et des runners. Ce projet ne possède pas encore de clé de
distribution vérifiée ni de version publique signée.

Le contrôle suivant ne signe, ne publie et n’installe rien. Il nécessite
Python 3.11+ et les outils Android SDK Build Tools 35.0.0 déjà installés.
La valeur `ORION_CERT_SHA256` est une empreinte publique connue à
l’avance, obtenue indépendamment de l’APK candidat, sans séparateurs.
Pour la première publication, omettre `--previous`. Pour une mise à jour,
utiliser le véritable APK de la dernière distribution.

```sh
python3 -B android/tests/verify-apk-update.py \
    --build-tools "$ANDROID_HOME/build-tools/35.0.0" \
    --trusted-cert "$ORION_CERT_SHA256" \
    --previous ./ORION-precedent.apk ./ORION-candidat.apk
```

Le contrôle exige une signature Android valide avec un seul certificat,
le paquet `org.orion.radar`, Android 8 minimum, et un APK non-débogable.
Pour une mise à jour, les certificats doivent être identiques et le code
version doit augmenter. Il imprime un reçu JSON (empreintes du fichier et
du certificat, paquet et version), sans chemin ni donnée privée. Le reçu
n’est ni une attestation de provenance du build ni un essai d’installation.
Aucune rotation de clé n’est prise en charge par ce contrôle.

La CI réutilise le contrôle avant sa mise à jour instrumentée avec deux
APK de test à certificat jetable. Une migration depuis un ancien APK
debug ne devient pas compatible grâce à ce contrôle. Si Android refuse
la mise à jour, ne pas désinstaller : vérifier d’abord que l’export
chiffré des positions existe, et qu’il s’ouvre avec sa phrase secrète
sur une installation de test. Le widget et les préférences ne font pas
partie de cet export.

[Documentation Android : apksigner](https://developer.android.com/tools/apksigner)
et [signature d’applications](https://developer.android.com/studio/publish/app-signing).

## Préparation de la version de distribution, sans clé sur GitHub

Pour le code 6 déjà préparé, utiliser exclusivement le dossier privé existant et le SHA épinglé ci-dessus. Ne pas répéter la préparation. Pour une future version autorisée, choisir le SHA Git complet du commit qualifié dont la CI **Android APK** a réussi et conserver le lien exact de cette exécution. Depuis un clone
neuf de confiance, sans fichiers locaux ignorés préexistants, avec JDK 17, Gradle 8.9, Python 3.11+
et SDK Android 35 / Build Tools 35.0.0, choisir un dossier privé hors de
tout dépôt Git. Le code version doit augmenter par rapport au dernier APK
de distribution réellement signé ; la valeur 6 ci-dessous illustre les commandes et le seuil minimal ; elle n'autorise ni une nouvelle préparation ni une publication.

```sh
git switch --detach "$ORION_SOURCE_COMMIT"
umask 077
mkdir -p "$HOME/orion-release"
python3 -B android/prepare-release.py \
    --build-tools "$ANDROID_HOME/build-tools/35.0.0" \
    --source-commit "$ORION_SOURCE_COMMIT" \
    --version-code 6 --output "$HOME/orion-release/ORION-6-unsigned.apk"
```

Le script construit la variante release non-débogable, aligne le fichier,
contrôle le paquet, le code version et l'API minimale puis imprime son
SHA-256 avec le commit Git, vérifié avant et après le build. Les modifications
suivies et les fichiers non suivis non ignorés sont refusés ; la vérification
Git ne contrôle ni les fichiers ignorés ni la chaîne d’outils locale. Il ne signe rien, ne remplace aucun fichier existant et ne crée
aucun APK installable. La CI Android existante exécute la même préparation
avec une version de test ; le résultat non signé reste temporaire, sans
nouvel artifact, horaire, permission ou runner payant. Le debug habituel
et son test de mise à jour restent inchangés.

Le mainteneur doit détenir une clé privée de distribution durable, avec
sauvegarde indépendante et phrase secrète hors Git et hors CI. Ne pas
générer une nouvelle clé si une clé de distribution existe déjà. Sur le
poste privé uniquement, avec la clé légitime et un alias connu, signer
l'APK aligné via les outils officiels :

```sh
"$ANDROID_HOME/build-tools/35.0.0/apksigner" sign \
    --ks "$HOME/orion-private/orion-release.jks" --ks-key-alias orion \
    --out "$HOME/orion-release/ORION-6.apk" \
    "$HOME/orion-release/ORION-6-unsigned.apk"
```

Les mots de passe sont saisis à l'invite locale, jamais dans la commande,
un fichier de configuration Git, un journal ou un service externe.
Vérifier ensuite le candidat avec verify-apk-update.py et le certificat
connu indépendamment ; fournir aussi le précédent APK de distribution
lorsqu'il existe. Ne publier que le candidat signé et vérifié, jamais la
clé, le fichier non signé ou une sauvegarde de positions. La mise à jour
d'un debug de certificat différent reste impossible ; préserver et
vérifier l'export chiffré avant toute migration, sans désinstaller sur
simple échec de mise à jour.

### Reçu de la première distribution et des mises à jour

Conserver dans un même reçu : SHA Git complet, lien de la CI verte pour
ce SHA, code version, SHA-256 de l’APK non signé du reçu de préparation,
SHA-256 de l’APK signé fourni par le vérificateur, et empreinte SHA-256
du certificat de distribution connue indépendamment. Comparer les codes
version et l’empreinte du certificat avant publication. Ne pas mettre
les chemins locaux, la clé ni les mots de passe dans le reçu.

Les deux hachages APK sont différents par construction. Ce reçu permet
de retrouver les fichiers vérifiés et le commit testé ; ce n’est ni
un build reproductible ni une preuve cryptographique que seule la
signature a changé. La CI teste séparément la construction sans clé,
et n’est pas signataire du fichier livré.

Sources : https://developer.android.com/build/building-cmdline ,
https://developer.android.com/tools/apksigner et
https://docs.github.com/en/actions/concepts/billing-and-usage (runners
standard du dépôt public gratuits ; quotas de compte non accessibles).

14 décembre : tests de version, manifeste, destination et état Git ajoutés.
Vérifier la CI du SHA exact avant intégration ; aucune clé créée, aucune signature durable, aucun essai
physique. Prochaine étape : contrôler la CI de ce candidat, puis préparer
la signature locale sous garde du mainteneur ; avancer sur les données et
le widget indépendamment de cette garde.


## Comparer le contenu avant et après signature

Après la signature locale, et **en complément obligatoire** du contrôle
du certificat avec verify-apk-update.py, comparer les deux fichiers privés
stables, sans les modifier pendant la vérification :

```sh
python3 -B android/verify-release-payload.py \
    "$HOME/orion-release/ORION-6-unsigned.apk" \
    "$HOME/orion-release/ORION-6.apk"
```

Le contrôle lit les entrées ZIP, compare leur taille, méthode de compression
et SHA-256 du contenu, refuse les entrées ambiguës ou chiffrées, et n'autorise
que l'ajout d'entrées de signature v1 de premier niveau. Les entrées
préexistantes ne sont jamais exemptées. Il borne le contenu décompressé à
256 Mio et 20 000 entrées. Conserver les deux empreintes du reçu et les
comparer aux reçus de préparation et de vérification du certificat.
Un refus arrête la publication ; ne pas désactiver les vérifications.
Ce contrôle n'analyse pas les blocs de signature v2/v3, ne compare pas
les métadonnées ZIP et ne valide pas cryptographiquement la signature.
Une archive synthétique ou non signée peut passer la comparaison : seule
la vérification indépendante par apksigner établit la signature valide.
Ce n'est pas une preuve de compilation reproductible ni un test physique.

14 décembre : PR 25 intégrée (e76c50d81be092d415b560add48f2e2532dd99ea),
CI Android [49383633234](https://github.com/Zanymonkey/Orion/actions/runs/49383633234)
verte. La CI du comparateur répète maintenant la signature sur le véritable
APK release non-débogable avec une clé jetable du runner. Elle vérifie
l'alignement, la correspondance des entrées ZIP, la signature à partir du
certificat extrait indépendamment, et le refus d'une autre empreinte. Les
fichiers du test ne sont pas publiés. Cette répétition n'établit pas la
garde d'une clé de distribution. La CI installe et lance également cet
APK release dans ses émulateurs API 26 et 35 avant les tests debug. Elle
retire ensuite l’APK jetable. Ce contrôle n’est ni un test physique, ni
une mise à jour depuis un APK déjà installé, ni une vérification du
placement du widget par le lanceur. Aucun nouvel horaire, permission,
service ou runner payant.


## Contrôle unifié de distribution (15 décembre 2026)

Sur le poste privé, après signature, utiliser le SHA-256 enregistré dans
le reçu de préparation **avant** signature, l'empreinte du certificat
connue indépendamment et le numéro de version prévu. Ne pas recalculer
une nouvelle référence de confiance à partir du candidat à vérifier.

```sh
python3 -B android/verify-distribution.py \
    --build-tools "$ANDROID_HOME/build-tools/35.0.0" \
    --prepared-sha256 "$ORION_UNSIGNED_SHA256" \
    --trusted-cert "$ORION_CERT_SHA256" --expected-version 6 \
    "$HOME/orion-release/ORION-6-unsigned.apk" "$HOME/orion-release/ORION-6.apk"
```

Pour une mise à jour, ajouter obligatoirement `--previous` avec le vrai
APK précédent. La commande vérifie l'alignement sans modifier le fichier,
la signature et le manifeste, la concordance du contenu ZIP et des
empreintes des deux reçus. Elle n'émet un reçu JSON commun qu'en cas de
succès de tous ces contrôles. Conserver ce reçu avec le SHA Git et le
lien de CI correspondant. Les fichiers doivent rester stables pendant
les contrôles ; le reçu ne prouve ni provenance cryptographique du build,
ni reproductibilité, ni installation physique. Ne jamais publier les
fichiers de préparation ni une clé.

PR 43 intégrée, CI main [49539443751](https://github.com/Zanymonkey/Orion/actions/runs/49539443751)
verte (API 26/35, signature jetable et continuité). Le nouveau contrôle
unifié dispose de cinq tests Python synthétiques réussis localement.
La répétition de signature existante le réutilise sans nouveau runner,
horaire, artifact, droit ou dépendance. Vérifier la CI du SHA candidat
avant fusion ; ni clé permanente ni appareil physique disponibles.
Poursuivre les données autorisées et le widget indépendamment de la
signature privée. Aucun signal automatique TWSE activé.


## Première installation sur un téléphone : préserver les données existantes

- **ORION web ou raccourci GitHub Pages** : conserver le site et ses
  données, sans vider le stockage du navigateur. Si des données doivent
  être archivées, **Connect → Exporter** produit un fichier
  `orion-private.json` non chiffré contenant le journal, les transactions
  et les signaux. Garder ce fichier privé, hors GitHub et hors du chat.
  L’APK n’importe pas ce fichier et ne synchronise pas ses données avec
  le site. Aucun seuil ni position n’est déduit automatiquement du journal.
- **ORION Android déjà installé** : préparer, si l’écran le permet, une
  [sauvegarde chiffrée des positions](android-position-backup.md) au format
  `.orionb`. Elle ne sauvegarde ni les réglages du widget ni les données web.
  Essayer la mise à jour normale ; si Android la refuse, ne pas forcer et ne
  pas désinstaller l’ancien APK. Sans sauvegarde native vérifiée, conserver
  l’installation qui contient les données.
- **Aperçu Android initial `7d9913b`** : cette version de test ne
  sait pas exporter les positions et désactive la sauvegarde Android.
  Si elle contient des positions à conserver, ne pas la désinstaller et
  ne pas supposer qu’un fichier `.orionb` existe. Une installation
  contenant des données doit rester intacte tant qu’une solution de
  récupération acceptable n’a pas été vérifiée.
- **Aucune installation Android existante** : installer l’APK de
  distribution vérifié au moyen des invites normales d’Android. La
  première ouverture est indépendante du site et de ChatGPT. Ajouter
  ensuite le widget depuis le sélecteur du lanceur. Un raccourci du site
  ne constitue pas un widget système.


## Isolation des émulateurs CI (15 décembre 2026)

Les PR 50 et 51 sont intégrées. La CI de main après PR 50
[49586836119](https://github.com/Zanymonkey/Orion/actions/runs/49586836119)
et la CI candidate de la PR 51
[49587051733](https://github.com/Zanymonkey/Orion/actions/runs/49587051733)
ont réussi. Après fusion de la PR 51, la CI main
[49588240333](https://github.com/Zanymonkey/Orion/actions/runs/49588240333)
a réussi le build, la signature jetable et l'étape API 35, mais a échoué
avant l'installation API 26 : ADB voyait encore un transport API 35 sur
emulator-5554. Ne pas considérer cette CI comme une validation de release.

Le candidat sépare les paires de ports ADB/console (5554/5555 pour API 35,
5556/5557 pour API 26), refuse un transport cible préexistant même hors
ligne et attend de façon bornée l'arrêt du processus lancé. La vérification
stricte de l'API réelle avant installation, tous les contrôles de signature,
les tests instrumentés et la continuité debug restent obligatoires.
Voir https://developer.android.com/studio/run/emulator-commandline#common.

Cinq tests de régression locaux sur SDK/ADB fictifs ont réussi :
`python3 -B android/tests/emulator-routing-check.py`. Ils ne constituent
pas un test d'émulateur ni une validation cryptographique. La CI du SHA
candidat doit être verte sur API 26 et 35 avant fusion ; vérifier ensuite
la CI de main et reprendre la distribution locale avec une clé durable,
les données autorisées et le widget. Aucun appareil physique ni clé
permanente testés, aucun nouvel horaire, droit, fournisseur ou service
payant. Le dépôt public reste sur ses runners standard gratuits ; quota
global du compte inaccessible.

## Stabilité des APK pendant la comparaison (15 décembre 2026)

La PR 64 est fusionnée après revue du SHA exact e2b5dc96dc017585eb28962bb833b31778392873 et [CI candidate Android 49657545036](https://github.com/Zanymonkey/Orion/actions/runs/49657545036) verte sur API 26/35 ; les PR 23 et 24 sont déjà intégrées. CI de main [49669029251](https://github.com/Zanymonkey/Orion/actions/runs/49669029251) en cours lors de la reprise, ne pas relancer.

Le comparateur de contenu exige deux fichiers réguliers distincts, y compris au niveau de l'identité du fichier (les liens physiques vers le même APK sont refusés). Il calcule les empreintes des deux archives avant et après l'inventaire ZIP : une modification détectée pendant cette comparaison invalide le reçu. Les contrôles existants d'intégrité et de signature restent obligatoires. Cette mesure ne garantit pas la résistance aux modifications concurrentes malveillantes ou aux substitutions transitoires entre outils : utiliser un répertoire privé et des fichiers immuables pendant toute la procédure.

Les cinq tests synthétiques du comparateur sont désormais exécutés avant la répétition de signature CI. Deux nouveaux tests reproduisent trois refus auparavant manquants (lien physique, modification de chacun des APK après inventaire). Échecs reproduits avant correction ; cinq tests locaux réussis après correction. Aucune clé permanente, aucun appareil physique ni donnée de marché réelle utilisés. Pas de nouvelle permission, source, licence, dépendance, tâche, rétention ou publication d'APK. Runners publics standard gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; quota global du compte inaccessible.

Prochaine reprise : vérifier la CI exacte du candidat avant fusion, puis poursuivre les parcours financiers autorisés et la distribution Android durable. Les alertes automatiques sur clôtures TWSE brutes restent désactivées.


## Stabilité du reçu SDK — 16 décembre 2026

PR 66 intégrée ; [CI candidate 49678394753](https://github.com/Zanymonkey/Orion/actions/runs/49678394753) et [CI main 49687838601](https://github.com/Zanymonkey/Orion/actions/runs/49687838601) réussies. Reprise depuis main `0e1e379c9d927f822774418e0322797e95e82cf1`, qui ajoute une publication macro indépendante ; aucune PR ouverte au contrôle. Aucun relancement des CI existantes.

Le vérificateur de certificat et de manifeste exige maintenant un fichier régulier et calcule le SHA-256 avant les outils SDK, puis après leur lecture. Un changement persistant pendant apksigner ou aapt invalide le reçu, aussi bien pour le candidat que pour l'APK précédent. Les contrôles de certificat indépendant, de manifeste, de version, d'alignement et de contenu restent obligatoires. Ce contrôle ne garantit pas la résistance aux substitutions temporaires ou concurrentes malveillantes : utiliser des APK stables dans un répertoire privé.

Six tests Python locaux réussis sur les fichiers exacts, dont un nouveau test avec deux mutations synthétiques reproduites en échec avant correction. Les outils SDK y sont simulés ; CI Android API 26/35 requise avant fusion. Aucun essai physique, certificat permanent ou nouveau cours réel. Aucun changement de fournisseur, droit, dépendance, horaire, rétention ou publication d'APK. [Runners standard publics gratuits](https://docs.github.com/en/actions/concepts/billing-and-usage). Stockage du dépôt : 165 artefacts actifs, 19 682 621 octets ; quota global du compte inaccessible.

Prochaine reprise : vérifier la CI exacte du candidat, puis poursuivre la distribution avec garde privée de la clé et les parcours financiers intégrés. Les alertes automatiques TWSE restent désactivées.


## Contrôle du premier passage de l’aperçu à une version signée

L’[artefact Android `7d9913b`](https://github.com/Zanymonkey/Orion/actions/runs/49289299149/artifacts/16753725797)
a le paquet `org.orion.radar`, la version Android interne 1 et une
signature de débogage. Le SHA-256 de l’APK est
`c3fb31a12cd05af38c1fc302706beab3bc9c6677f124956813213faaa10abc29`,
et l’empreinte publique de son certificat est
`a0bf4699cab6e0fc501d6f4f0ba2643a1d03dfb84507a16251f23a79b5e2497b`.
Ce sont des empreintes distinctes de celle du ZIP GitHub. Elles ne
prouvent pas une installation sur un téléphone.

Avec la version durable effectivement signée et vérifiée, passer
`--legacy-preview chemin/ORION-Android-7d9913b.apk` à
`verify-distribution.py` en plus des paramètres normaux. Le vérificateur
refuse le certificat de débogage historique comme clé de distribution
et vérifie l’identité exacte du fichier d’aperçu. Le reçu
`distribution_checks_passed_preview_update_not_supported` valide les
fichiers du candidat, **pas** une mise à jour sur cet aperçu. Ce mode
n’est pas interchangeable avec `--previous`, réservé à la vraie
continuité entre versions de distribution. Un APK inconnu n’est pas
classé comme cet aperçu.

Si l’aperçu contenant des positions ne peut être remplacé, le conserver
sans désinstallation. Seules les versions proposant effectivement
l’export chiffré peuvent produire un `.orionb`. Une version durable
pour un téléphone sans APK existant reste une installation distincte ;
ne pas promettre de migration, de restauration ou de test physique.


## Reçu de distribution cohérent de bout en bout — 16 décembre 2026

Reprise sur main `fccff5b85793bd3c74d2a648fc8670732887b5d5`, PR 85 et 86 intégrées, aucune PR ouverte. [CI Android de main 49805494472](https://github.com/Zanymonkey/Orion/actions/runs/49805494472) réussie, signature jetable, API 35 et 26 ; [Python 49805725898](https://github.com/Zanymonkey/Orion/actions/runs/49805725898) et [radar 49805725981](https://github.com/Zanymonkey/Orion/actions/runs/49805725981) réussis. Six workflows et le cahier des charges relus. La publication radar suivante confirme SEC sans contact configuré et GlobeNewswire HTTP 403 ; aucune tentative de contournement.

Le vérificateur de distribution calcule les deux empreintes avant zipalign et après toutes les vérifications, y compris le contrôle éventuel de l'aperçu. Le reçu d'alignement ne peut plus être associé à un APK différent dont les deux autres reçus concorderaient. L'empreinte préparée et l'identité distincte des fichiers sont contrôlées avant le SDK. Trois substitutions persistantes synthétiques reproduites en échec avant correction ; 11 tests Python réussis après correction. Les outils SDK sont simulés dans ces tests. Ce contrôle ne protège pas contre une substitution temporaire restaurée avant la lecture suivante ni contre un SDK compromis ; conserver des fichiers stables et un répertoire privé. Aucune signature permanente, installation physique ou publication de release effectuée.

CI Android du SHA candidat obligatoire avant fusion. Aucun nouveau fournisseur, droit, dépendance, horaire, rétention, achat ni donnée tierce. 197 artefacts actifs, 24 706 587 octets ; quota global du compte inaccessible. [Runners standard publics gratuits](https://docs.github.com/en/actions/concepts/billing-and-usage). La gratuité ne suffit pas à autoriser un service de production permanent sur Actions : les [conditions GitHub](https://docs.github.com/en/site-policy/github-terms/github-terms-for-additional-products-and-features) prévoient l'usage de développement/test ; ne pas étendre cette dépendance sans vérifier l'autorisation applicable. Étudier une collecte native sur appareil connecté ou un hébergement gratuit explicitement autorisé. Aucun changement de la collecte existante dans ce lot.

Prochaine reprise : vérifier CI exacte du candidat, continuer les parcours financiers intégrés et la distribution avec garde privée de la clé. Ne pas désinstaller l'ancien APK sans export chiffré vérifié. Les alertes automatiques TWSE restent désactivées.


## Stabilité de l’APK de référence — 16 décembre 2026

Reprise sur main `2c50c29c654d656241650e6941f5ebf2491c33ce`, PR 87 intégrée et aucune PR ouverte au contrôle. [CI candidate 49812714221](https://github.com/Zanymonkey/Orion/actions/runs/49812714221) et [CI Android de main 49818544005](https://github.com/Zanymonkey/Orion/actions/runs/49818544005) réussies (installation, widget, signature jetable et continuité sur API 26 et 35). Six workflows et le cahier des charges relus.

Le vérificateur de distribution lie aussi l’APK de référence (version précédente ou aperçu historique) à son empreinte avant et après toute la procédure. Il refuse un fichier identique à l’un des deux APK candidats, un reçu de version précédente absent ou inattendu et une empreinte de référence incohérente. La broche historique et les règles de signature ne changent pas. Six scénarios de défaut ont été reproduits avant correction ; 14 tests Python locaux réussis après correction avec SDK simulé et fichiers synthétiques. Les deux blobs de code et tests sont identiques aux fichiers testés localement. Ce contrôle ne détecte pas une substitution temporaire restaurée avant la lecture suivante ; garder les fichiers et outils dans un répertoire privé stable. Aucun certificat permanent ni téléphone physique testé.

199 artefacts actifs, 25 030 187 octets au contrôle paginé ; quota global inaccessible. [Runners standard publics gratuits](https://docs.github.com/en/actions/concepts/billing-and-usage). Aucun achat, permission, dépendance, horaire, rétention, fournisseur ou donnée tierce supplémentaire. CI Android exacte du candidat requise avant fusion.

Prochaine reprise : vérifier cette CI, puis poursuivre les parcours intégrés de recherche, analyse et positions avec données autorisées ainsi que la distribution Android durable avec garde privée de clé. Ne pas désinstaller l’ancien APK sans export chiffré vérifié ; aucune activation des alertes automatiques TWSE.


## Reprise du 18 décembre — répétition code 5 et test de recréation

PR #146 fusionnée sur `408925497506620e6d3291975f40b031aaf67fd9` après revue de `2d4314f3fc8d77ef92bc3dccd1665c64831a44a6` et [CI push 50398841340](https://github.com/Zanymonkey/Orion/actions/runs/50398841340) verte : préparation code 5, signature jetable, émulateurs API 26/35, widget et continuité debug. La [CI de main 50405373680](https://github.com/Zanymonkey/Orion/actions/runs/50405373680) est en cours au relevé ; ne pas relancer. Aucun candidat de distribution sélectionné, aucune clé durable ni installation physique. La répétition jetable n'est pas une diffusion. Codes 3 et 4 retirés.

Lot suivant : deux régressions instrumentées sur recréation réelle de PositionsActivity après consommation ou annulation de l'association, avec correction de même séance conservée après nouvelle sauvegarde. Remplir le formulaire sans cliquer Modifier après recréation afin de ne pas masquer une réactivation. Aucune modification du code d'exécution ni de la signature. CI exacte obligatoire ; git direct DNS indisponible, Gradle local absent. Aucun achat, permission, dépendance, horaire, rétention ni publication de donnée tierce. Six workflows relus ; 275 artefacts actifs / 41 104 856 octets, quota global inaccessible. Runners publics standard https://docs.github.com/en/actions/concepts/billing-and-usage et licence https://data.gov.tw/en/license revérifiés.

Radar planifié [50405109668](https://github.com/Zanymonkey/Orion/actions/runs/50405109668) réussi à 22:50 UTC : SEC 40 entrées, TWSE 18415 accessible (0 retenue), TPEX 18418 65 codes distincts, GlobeNewswire 403 avec délai jusqu'au 19 décembre 21:53 UTC (ne pas anticiper). TWSE planifié [50313797202](https://github.com/Zanymonkey/Orion/actions/runs/50313797202) réussi indépendamment. Les exécutions Radar restent irrégulières. Suite : vérifier CI exacte de main puis le nouveau test, poursuivre le circuit unique de qualification sans présumer une installation, et contrôler le prochain bulletin après le délai fournisseur. Aucune alerte automatique TWSE brute.


## Publication locale complète du fichier non signé — 20 décembre 2026 (candidat)

Reprise sur main `6d3426de506fe8a25b38912a5974720f55d05f08`, après fusion #179 : CI candidate [50621671466](https://github.com/Zanymonkey/Orion/actions/runs/50621671466) réussie, API 26/35, widget, signature jetable et continuité ; [CI main 50628136567](https://github.com/Zanymonkey/Orion/actions/runs/50628136567) en cours. Aucun autre PR ouvert au relevé. Six workflows relus.

La préparation publie désormais l'APK aligné complet par lien physique exclusif depuis un dossier temporaire sur le même système de fichiers, après calcul du SHA-256, avec mode 0600. Elle refuse les liens symboliques finaux même cassés. Une collision ou un échec du lien ne laisse pas un APK partiellement copié et ne remplace aucun fichier. Utiliser un dossier privé sur un système de fichiers prenant en charge les liens physiques ; sinon la préparation échoue, sans repli non atomique. Cela ne garantit pas la durabilité après coupure électrique ni la résistance à des modifications malveillantes concurrentes. Deux tests Python isolés réussis localement (fichiers synthétiques, échec simulé, collision, lien cassé et conservation après suppression du temporaire) ; deux tests ajoutés à la CI existante. CI exacte requise avant fusion.

Radar dernier bulletin 11:18 UTC : 180 titres, quatre sources sur cinq, SEC 40 entrées ; GlobeNewswire délai jusqu'à 21:59 UTC respecté. Derniers runs planifiés Radar 50591238281 et TWSE 50313797202 réussis ; cadence Radar irrégulière. Six workflows sans changement, 307 artefacts recensés, quota global inaccessible. Gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiées. Aucun achat, permission, dépendance, horaire ni publication de donnée tierce. Git direct DNS indisponible, Gradle local absent. Aucun APK produit localement, aucun téléphone physique ni clé durable testés. Le candidat code 5 précédent est préservé, aucun dossier concurrent ni nouvelle signature. Suite : vérifier CI exacte du candidat et de main, poursuivre qualification dans le circuit privé unique et parcours financiers locaux. Aucune alerte automatique TWSE brute. V1 non livrée.


## 20 décembre — empêcher la réintroduction du code 5 (candidat main)

PR #185 intégrée `69d213b57a2e1dbc2531f2b8a31c4c6063f5de81`, CI candidate [50679063545](https://github.com/Zanymonkey/Orion/actions/runs/50679063545) réussie ; CI main Python [50685240527](https://github.com/Zanymonkey/Orion/actions/runs/50685240527) et Radar [50685240489](https://github.com/Zanymonkey/Orion/actions/runs/50685240489) réussies. Reprise main `de15cf6432942c8729a06977d7c81e7164a231e5`, aucun PR ouvert, six workflows relus.

Main permettait encore de préparer et de vérifier un code 5, et les exemples actifs le recommandaient. Le seuil des outils passe à 6, y compris appel direct de préparation, avec régression sur les versions retirées. La répétition jetable de la CI existante utilise le code 6 ; elle ne qualifie ni ne modifie la branche de distribution épinglée, ne crée aucun dossier concurrent ni nouvelle version de distribution. Quatre tests isolés locaux sur les gardes de version réussis ; tests du dépôt et SDK en CI à confirmer avant fusion. Git direct DNS indisponible, Gradle et ADB absents. Aucune signature durable, appareil physique ou publication de release vérifiés. Aucune permission, dépendance, horaire, rétention, source ou achat ajouté. 311 artefacts actifs / 49 596 357 octets recensés, quota global inaccessible ; runners publics standard https://docs.github.com/en/actions/concepts/billing-and-usage et licence https://data.gov.tw/en/datasets/11549 revérifiés.

Radar réel 21:56 UTC, 180 titres, quatre sources sur cinq, SEC 40, TPEX trois codes distincts ; pause GlobeNewswire jusqu’à 21:59:45 UTC encore respectée à ce relevé. Derniers runs planifiés distincts Radar 50663564748 (20 décembre) et TWSE 50313797202 (18 décembre) réussis. Cadence Radar irrégulière. Suite : vérifier CI exacte du lot, reprise fournisseur après délai et poursuivre parcours intégrés. Code 6 épinglé inchangé, signature locale sur poste privé approuvé et test physique encore nécessaires. Ne pas activer les alertes automatiques TWSE brutes. V1 non livrée.


## 21 décembre — vérification SDK au démarrage de l'émulateur (candidat main)

Reprise main `bdd367cbe1636ed12657ef3a87ea8c39ce147e8e`, PR #189 ouverte sur le moteur financier (fichiers distincts). [CI Python 50704603242](https://github.com/Zanymonkey/Orion/actions/runs/50704603242) réussie ; [Android 50704603281](https://github.com/Zanymonkey/Orion/actions/runs/50704603281), tentative 1 : échec API 26 avec code 255 avant affichage du SDK et instrumentation ; API 35 réussie. Cause exacte non démontrée. Une relance des seuls jobs échoués au SHA inchangé a été demandée. CI main précédente 50704417232 réussie. Six workflows relus.

La lecture ADB du SDK fait partie de la boucle de disponibilité déjà bornée : une commande en échec (même avec sortie) ou une sortie vide ne valide rien. Un SDK non vide différent de celui attendu reste un échec immédiat. Aucune installation ni instrumentation avant validation, ports, limites, assertions et clé jetable inchangés. Cinq contrôles locaux sur extrait avec faux ADB : reproduction de l'ancien code 255, nominal, échec transitoire avec sortie, sortie vide, refus du mauvais SDK. Trois cas ajoutés à la suite de simulation du dépôt ; CI exacte requise, pas de test Android local ni physique (Git direct DNS indisponible, Gradle/ADB absents). Ce correctif traite une piste plausible, pas une preuve de cause du run en échec.

Radar 21 décembre 01:00 UTC, publication issue du push [50704513564](https://github.com/Zanymonkey/Orion/actions/runs/50704513564), quatre sources sur cinq, SEC 40, TWSE 18415 valide (0 entrée) ; GlobeNewswire 403, pause jusqu'au 21 décembre 22:29:48 UTC. Derniers runs planifiés distincts Radar 50688755624 (20 décembre) et TWSE 50313797202 (18 décembre) réussis, cadence irrégulière. Dépôt public, 314 artefacts recensés, quota global inaccessible ; runners standard publics gratuits https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiés. Aucun achat, permission, dépendance, horaire ou source ajouté.

Candidat distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intact, [CI exacte 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie et étapes vérifiées. Aucune release GitHub, aucune nouvelle preuve de signature durable ou essai physique. Aucun dossier concurrent. Alertes automatiques TWSE brutes désactivées. Suite : vérifier les deux PR et CI exactes, fusionner seulement après succès et revue, poursuivre les parcours intégrés. V1 non livrée.


### 21 décembre — diagnostic du démarrage API 26 (candidat)

PR #193 fusionnée sur `85ceb98647871177ad6820875f13931978568092` après revue du SHA exact et [CI push 50731715816](https://github.com/Zanymonkey/Orion/actions/runs/50731715816) réussie, toutes étapes vérifiées. La CI main précédente [50731599107](https://github.com/Zanymonkey/Orion/actions/runs/50731599107) a échoué avant installation sur API 26 : transport présent, délai de démarrage/SDK dépassé, cause précise non établie. La CI du nouveau main [50739215434](https://github.com/Zanymonkey/Orion/actions/runs/50739215434) est en cours au relevé, pas de relance. Aucun autre PR ouvert après fusion.

Candidat : distinguer attente du démarrage, du gestionnaire de paquets et du SDK, sans afficher de données de l'appareil ni allonger le délai de 600 s. Refuser les réponses ADB échouées même avec sortie plausible, et les réponses du gestionnaire de paquets vides ou non conformes même si le code retour vaut zéro. SDK exact obligatoire avant installation ; les tests applicatifs restent inchangés. Neuf cas synthétiques locaux réussis sur la fonction isolée, trois scénarios ajoutés à la simulation intégrée ; CI exacte requise. Git direct DNS indisponible, Gradle/ADB absents localement. Pas de preuve de correction du timeout réel à ce stade.

Six workflows relus, dépôt public, 321 artefacts recensés, quota global inaccessible. Gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licence TWSE https://data.gov.tw/en/datasets/11549 revérifiées. Aucun achat, permission, dépendance, horaire, fournisseur ou donnée publié. Radar planifié [50712799764](https://github.com/Zanymonkey/Orion/actions/runs/50712799764) à 02:14 UTC, 180 titres, 3/5 sources, SEC 40, TWSE 18415 panne transport, GlobeNewswire délai jusqu'à 22:29:48 UTC respecté ; contrôle TWSE indépendant [50313797202](https://github.com/Zanymonkey/Orion/actions/runs/50313797202) réussi le 18 décembre.

Distribution code 6 seule, SHA `73175a65cc78af1fb262879b4c39546b67416c4a`, [CI 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) étapes réussies. Aucune release, aucune nouvelle preuve de signature durable ni essai physique ; candidat non modifié. Alertes TWSE brutes désactivées. Suite : vérifier CI exacte et main, analyser la phase du prochain échec si récidive ; poursuivre parcours financiers natifs. V1 non livrée.


## 21 décembre — diagnostic du démarrage API 26 (candidat main)

Reprise main `e0a0afab18306d573390bc73564fb4fb48316313`, #205 déjà fusionnée. [CI candidate exacte 50874339609](https://github.com/Zanymonkey/Orion/actions/runs/50874339609) réussie, toutes étapes vérifiées. [CI main 50885003656](https://github.com/Zanymonkey/Orion/actions/runs/50885003656) : compilation, signature jetable et API 35 réussies, API 26 en échec avant installation (délai de 600 s dépassé, dernier stade boot-property ; journal émulateur « Boot completed », transport présent). Cause précise non établie. Relance des seuls jobs échoués demandée sur le SHA main exact 4f1b5b54321af4ecef00189d970f9df9dfa566ef, tentative 1 terminée au préalable.

Le candidat distingue quatre états du contrôle de démarrage : commande ADB en échec (même avec sortie plausible), propriété vide, propriété à zéro et valeur inattendue. Seul 1 reste accepté ; contrôles du gestionnaire de paquets et du SDK exact, délais et assertions inchangés. Aucun contenu brut de propriété ajouté au journal. Six cas synthétiques réussis localement sur la fonction isolée Bash, dont échec avec sortie plausible, vide, zéro, inattendu, CRLF et nominal ; trois cas ajoutés à la simulation intégrale existante (CI requise). Ce diagnostic ne prouve ni ne prétend corriger la cause du timeout réel. Git direct DNS indisponible, Gradle/ADB absents localement.

Six workflows relus, 304 artefacts recensés, quota global inaccessible ; licence TWSE https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire, rétention ni fournisseur supplémentaire. Radar planifié [50876468114](https://github.com/Zanymonkey/Orion/actions/runs/50876468114) à 19:05 UTC le 21 décembre, 261 titres, quatre sources sur cinq, SEC 40, TWSE 18415 valide, pause GlobeNewswire jusqu’à 22:29:48 UTC respectée ; TWSE indépendant [50854059808](https://github.com/Zanymonkey/Orion/actions/runs/50854059808) réussi. Cadence irrégulière.

Candidat distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intact ; [CI exacte push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie et étapes vérifiées. Aucune release GitHub, aucune nouvelle preuve de signature durable ni essai physique. Poste privé approuvé sous garde du propriétaire ou signature locale nécessaire, jamais de transmission de clé ou mot de passe ; aucun dossier concurrent. Alertes automatiques TWSE brutes désactivées. Suite : vérifier relance main et CI exacte du candidat, puis poursuivre les parcours financiers locaux. V1 non livrée.


### 26 décembre — isolation des fixtures d'alertes (candidat main)

Reprise main `85892bce1a7fed231b5ce8d05f121419fa8bcef4`, #221 ouverte, non modifiée. [CI push #221 51874306559](https://github.com/Zanymonkey/Orion/actions/runs/51874306559) échouée sur API 35 : « Cancelled refresh at entry keeps empty cache » ; [CI main 51874196054](https://github.com/Zanymonkey/Orion/actions/runs/51874196054) échouée sur API 35 : retour du sélecteur système vers le package android. Compilation, lint, tests locaux CI et signature jetable réussis sur les deux ; API 26 non exécutée. Le job réel lancé par MainActivity peut écrire dans le cache utilisé par les fixtures : hypothèse de concurrence, pas cause démontrée. Déplacer les scénarios d'alertes avant le lancement de MainActivity, vérifier l'absence de job public, conserver le test réel de planification opt-in et initialiser seulement le consentement synthétique de la fixture suivante (sans nouveau job périodique). Aucune assertion métier supprimée, aucun changement de production. Le défaut distinct du sélecteur reste à diagnostiquer si reproduit. CI push exacte requise ; pas de fusion avant succès, vérifier aussi main. Git direct DNS indisponible, Gradle/ADB absents localement. Pas de test physique.

Six workflows relus, dépôt public, permissions inchangées. Radar planifié [51868662495](https://github.com/Zanymonkey/Orion/actions/runs/51868662495) réussi, 500 titres, 4/5 sources, SEC 40, TWSE 18415 valide (0 entrée), TPEX 18418 valide (5 identités). GlobeNewswire toujours limité jusqu'au 26 décembre 14:01:37 UTC, aucun contournement. TWSE indépendant [51804263497](https://github.com/Zanymonkey/Orion/actions/runs/51804263497) réussi. Liste des runs planifiés récents filtrée par workflow non accessible via le connecteur ; dates des runs précédemment identifiés et étapes vérifiées, cadence actuelle non certifiée. Gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licence https://data.gov.tw/en/license revérifiées ; quota global inaccessible. Aucun achat, permission, dépendance, horaire, rétention ni source ajouté.

Code 6 distribution `73175a65cc78af1fb262879b4c39546b67416c4a` intact ; [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) réussie, étapes vérifiées API 26/35, signature jetable, widget, continuité. Aucune release GitHub, aucune nouvelle preuve accessible de signature durable ni essai physique. Poste privé approuvé sous garde du propriétaire ou signature locale requis. Pas de clé ni mot de passe transmis, pas de nouveau dossier, pas de réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier CI exacte du candidat, puis traiter #221 après intégration du correctif et vérifier le retour du sélecteur système. V1 non livrée.


#### 26 décembre — deuxième tentative d'isolation

La [CI push 51880874711](https://github.com/Zanymonkey/Orion/actions/runs/51880874711) sur `a043adcedf2d38516af8f34b3cd9a9b3404bedfa` a échoué sur API 35 : « No public feed job before synthetic inbox checks » (RuntimeSmoke:3362). Compilation, lint, tests locaux CI et répétition de signature jetable réussis ; API 26 non exécutée. Le code de PublicAlertRefresh montre que son onStartJob peut demander un PublicFeedJob distinct ; l'opt-out annule le job périodique mais pas ce job public partagé. Le premier correctif isolait MainActivity, pas cette seconde voie. Exécuter le scénario de bulletin avant toute planification réelle ; préparer permission de test, canal et consentement synthétique sans activer le périodique. Conserver intégralement les assertions de notification, d'annulation et le test réel de planification/récupération ensuite. Aucun changement de production. Vérification statique des deux remplacements ; CI Android exacte requise, aucun test physique ni compilation locale revendiqués. Le défaut de retour du sélecteur système reste séparé.

Main au relevé `85892bce1a7fed231b5ce8d05f121419fa8bcef4` ; #221 et #222 seules ouvertes, #221 toujours en échec et laissée intacte. [Radar push 51874382714](https://github.com/Zanymonkey/Orion/actions/runs/51874382714) réussi sur main. Liste planifiée globale vérifiée : [Radar 51868662495](https://github.com/Zanymonkey/Orion/actions/runs/51868662495) dernier le 26 décembre à 00:08 UTC, [TWSE 51804263497](https://github.com/Zanymonkey/Orion/actions/runs/51804263497) dernier le 25 décembre à 15:05 UTC. Radar actuel : 500 titres, 4/5 sources, SEC 40, TWSE 18415 valide, GlobeNewswire 403 (pause jusqu'à 14:01:37 UTC le 26 décembre). Six workflows relus, 114 artefacts recensés, quota global inaccessible ; gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage et licence https://data.gov.tw/en/license revérifiées. Aucun achat, nouvel horaire, permission de production, dépendance, fournisseur ou données tiers ajouté.

Code 6 intact ; CI push exacte 50656459130 réussie, API 26/35, signature jetable, widget, continuité ; aucune release publiée. Aucune preuve nouvelle de signature durable ni essai physique. Pas de relance de qualification ni de modification du candidat de distribution. Prochaine reprise : CI push exacte de #222, puis réintégration de #221 sur main validée et contrôle du sélecteur si échec reproduit. V1 non livrée.


### 29 décembre — diagnostic du retour système intermittent (candidat main)

Reprise main `4d43b17b43e3777e491293f7e89ed720c11c786f`, PR #300 ouverte sur `bd31c38121e4b78ba5afc5b41d5a4a771c00f0cf`, laissée intacte. [CI push 52557850753](https://github.com/Zanymonkey/Orion/actions/runs/52557850753) : compilation, lint, parité, signature jetable et démarrage release API 35 réussis ; échec du retour du sélecteur système avec package foreground android, API 26 non exécutée. Le même symptôme était documenté le 26 décembre. Relance des jobs échoués sur ce SHA exact acceptée, pas de fusion avant CI verte. [CI main 52557437539](https://github.com/Zanymonkey/Orion/actions/runs/52557437539) verte ; [publication 52558609558](https://github.com/Zanymonkey/Orion/actions/runs/52558609558) verte.

Chantier test uniquement : conserver au maximum huit transitions de package distinctes consécutives et la classe de la racine d'accessibilité lors d'un timeout. Les identifiants sont bornés et filtrés, aucun contenu de document ni libellé de fenêtre. Le délai, l'attente de retour réel, les assertions et la restriction du second Back au seul DocumentsUI restent inchangés. Cinq nouveaux contrôles déterministes de trace dans la suite Java existante ; CI complète requise. Cause du retour android non établie, aucune correction de production ni essai physique revendiqué.

Six workflows relus. Radar 29 décembre 15:01 UTC : 500 titres, 4/5 sources, SEC 40, TWSE 18415 et TPEX 18418 valides, GlobeNewswire 403 et pause jusqu'à 17:00:45 UTC. Derniers runs planifiés distincts [Radar 52522685759](https://github.com/Zanymonkey/Orion/actions/runs/52522685759) et [TWSE 52557689753](https://github.com/Zanymonkey/Orion/actions/runs/52557689753) verts ; cadence irrégulière. Dépôt public, droits push, 178 artefacts recensés, quota global inaccessible ; licence https://data.gov.tw/en/datasets/11549 et gratuité standard public https://docs.github.com/en/actions/concepts/billing-and-usage revérifiées. Aucun achat, permission, dépendance, horaire ni fournisseur ajouté.

Candidat distribution code 6 `73175a65cc78af1fb262879b4c39546b67416c4a` intact, [CI push 50656459130](https://github.com/Zanymonkey/Orion/actions/runs/50656459130) verte, aucune release GitHub ni nouvelle preuve accessible de signature durable. Poste privé approuvé sous garde du propriétaire ou signature locale requis ; jamais de clé ni mot de passe transmis. Pas de dossier concurrent, pas de réinstallation. Alertes automatiques TWSE brutes désactivées. Suite : vérifier la relance #300 et la CI du diagnostic, ne fusionner que les SHA revus et verts ; exploiter les diagnostics si le défaut revient. V1 non livrée.
