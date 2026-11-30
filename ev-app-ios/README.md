<!-- EV Supervision Lite — built by Kevin Vavelin, Codetics — https://codetics.fr — LicenseRef-Codetics-Attribution-1.0 -->
# EV App pour iOS

Application client SwiftUI (iOS 26.2 minimum) du serveur `ev-server`. Elle couvre uniquement le parcours conducteur : aucune fonction d’administration.

Le scanner reconnaît aussi le QR code d’un autre opérateur : le conducteur choisit entre le site de l’opérateur et l’application, qui retrouve la borne par son identifiant EVSE (`FR*ABC*E12345*1`), lu dans le lien ou saisi à la main. CarPlay affiche les bornes proches avec leurs connecteurs, filtre les bornes disponibles, suit la charge et demande confirmation avant de l’arrêter.

## Configurer avant de publier

Remplacez toutes les valeurs `__…__` :

| Fichier | Clé | Exemple |
|---|---|---|
| `EV App/EV App/AppConfiguration.plist` | `API_URL` : serveur Java, joignable publiquement | `https://supervision.reseau.fr` |
| | `PORTAL_URL` : `APP_PUBLIC_URL` du serveur, celle des QR codes | `https://supervision.reseau.fr` |
| | `WORKSPACE_SLUG` : identifiant de l’espace client | `reseau` |
| | `BRAND_NAME`, `SUPPORT_EMAIL`, `PRIVACY_POLICY_URL` | |
| `EV App/Config/EVApp.entitlements` | `applinks:__APP_LINK_HOST__` | `applinks:supervision.reseau.fr` |

Trois contrôles empêchent de publier une copie non configurée :

1. La phase de compilation `Verify configuration` (`Config/verify-configuration.sh`) **fait échouer toute compilation Release** s’il reste une valeur à remplacer, une adresse non HTTPS ou un fichier source sans licence. En Debug, ce sont des avertissements.
2. Au lancement, `ConfigurationValidator` affiche la liste des problèmes et n’appelle aucun serveur.
3. L’application interroge ensuite `/api/v1/public/mobile/configuration` et refuse un serveur injoignable ou incompatible.

## Capacités Apple à obtenir

Renseignez votre équipe et votre identifiant d’application dans Xcode, puis activez :

| Capacité | Démarche |
|---|---|
| Push Notifications | Standard. Créez une clé APNs `.p8` pour le serveur. |
| NFC Tag Reading | Standard. |
| Associated Domains | Standard. Définissez `APPLE_APP_IDS` sur le tableau de bord. |
| CarPlay `carplay-charging` | **Demande à Apple**, sur dossier : developer.apple.com/contact/carplay |
| Passes Apple Wallet | Standard pour le Pass Type ID et son certificat. |
| Passes NFC | **Demande à Apple**, sur dossier : developer.apple.com/contact/passkit |
| App Groups | Standard. Voir [Configurer l’App Group](#configurer-lapp-group). |

Tant que l’autorisation CarPlay n’est pas accordée, retirez `com.apple.developer.carplay-charging` de `Config/EVApp.entitlements` : sinon le profil de signature ne correspond pas.

## Configurer l’App Group

L’application écrit l’état de la charge dans un conteneur partagé (App Group) ; les widgets le lisent. Sans ce groupe, les widgets restent bloqués sur « Connectez-vous pour suivre vos charges », même quand le conducteur est connecté.

Le nom du groupe vient d’un seul réglage de compilation, `EV_APP_GROUP`, défini au niveau du **projet** (valeur par défaut : `group.fr.codetics.EV-App`). `Config/EVApp.entitlements`, `Config/EVWidgets.entitlements`, `Config/Info.plist` et `Config/EVWidgets-Info.plist` le reprennent : ne mettez jamais le nom du groupe en dur dans ces fichiers.

### Signature automatique (recommandée)

1. Dans Xcode, sélectionnez le projet, puis la cible **EV App** > **Signing & Capabilities**. Cochez **Automatically manage signing** et choisissez votre équipe.
2. Faites de même pour la cible **EV Widgets**, avec la **même** équipe.
3. Vérifiez que la capacité **App Groups** apparaît sur les deux cibles avec le groupe coché. S’il apparaît en rouge, cliquez sur le bouton d’actualisation : Xcode enregistre le groupe et l’ajoute aux deux identifiants d’application.
4. Compilez une première fois sur un appareil : Xcode régénère les profils avec le groupe.

### Signature manuelle

1. Sur developer.apple.com > **Certificates, Identifiers & Profiles** > **Identifiers**, cliquez sur **+**, choisissez **App Groups** et créez l’identifiant `group.<identifiant de l’application>`, par exemple `group.fr.codetics.EV-App`.
2. Ouvrez l’identifiant de l’application (`fr.codetics.EV-App`), cochez **App Groups**, cliquez sur **Configure** et sélectionnez le groupe. Enregistrez.
3. Créez, si besoin, l’identifiant de l’extension (`fr.codetics.EV-App.Widgets`), puis cochez **App Groups** avec le même groupe. L’extension n’a besoin d’aucune autre capacité.
4. Régénérez les deux profils de provisionnement (application et extension), téléchargez-les et choisissez-les dans **Signing & Capabilities** de chaque cible.

### Changer l’identifiant de l’application

Pour publier sous votre propre identifiant, par exemple `com.reseau.app` :

1. Cible **EV App** : `PRODUCT_BUNDLE_IDENTIFIER = com.reseau.app`.
2. Cible **EV Widgets** : `PRODUCT_BUNDLE_IDENTIFIER = com.reseau.app.Widgets`. Il doit commencer par l’identifiant de l’application.
3. Projet (pas une cible), Debug et Release : `EV_APP_GROUP = group.com.reseau.app`.
4. Enregistrez le groupe comme décrit plus haut.

La phase `Verify configuration` signale un `EV_APP_GROUP` qui ne commence pas par `group.`, ou resté sur `group.fr.codetics.EV-App` alors que l’identifiant a changé. C’est une erreur en Release et un avertissement en Debug.

### Vérifier

1. Installez l’application, connectez-vous, puis ajoutez le widget **Charge** sur l’écran d’accueil : il doit afficher « Aucune charge en cours » et non l’invitation à se connecter.
2. En cas de doute, contrôlez les droits de l’application signée : `codesign -d --entitlements - "EV App.app"` et `codesign -d --entitlements - "EV App.app/PlugIns/EV Widgets.appex"` doivent lister le même groupe sous `com.apple.security.application-groups`.

## Configurer le serveur

Variables décrites dans `ev-server/.env.example` : `APNS_*` pour les notifications, `WALLET_*` pour Apple Wallet, `APP_SESSION_DAYS` pour la durée des sessions de l’application. Sans ces valeurs, l’application masque ou signale proprement la fonction correspondante.

Le mandataire doit transmettre `/api/v1/*` au serveur Java et figurer dans `APP_TRUSTED_PROXIES` : voir `docs/deploiement/README.md`.

## Widgets, Live Activities et Siri

La cible `EV Widgets` (extension WidgetKit) et le dossier `EV Shared`, compilé dans l’application et dans l’extension, ajoutent :

- **Widgets** de l’écran d’accueil (petit, moyen) et de l’écran verrouillé (circulaire, rectangulaire, en ligne) : énergie, puissance, durée qui défile, niveau de batterie, prix estimé. Sans charge en cours, le widget ouvre l’onglet Charge. L’application met le widget à jour à chaque rafraîchissement. Les notifications de début et de fin de session la réveillent en arrière-plan (`content-available`) pour qu’il suive aussi une charge lancée avec un badge.
- **Live Activity** sur l’écran verrouillé et dans la Dynamic Island, pour chaque session du conducteur. Un bouton arrête la charge sans ouvrir l’application. Le serveur la pilote par APNs :
  - **Démarrage** : pour une session lancée sans l’application (badge passé sur la borne, application fermée), le serveur démarre lui-même l’activité grâce au jeton *push-to-start* que l’application enregistre à la connexion. Il attend 20 secondes, pour qu’une session lancée depuis l’application garde l’activité créée par celle-ci. Il ne démarre rien pour une session de plus de 15 minutes. Si l’application et le serveur en créent une chacun, l’application supprime le doublon.
  - **Mises à jour** : l’application, ou le système après un démarrage par le serveur, transmet le jeton propre à l’activité. Le serveur pousse alors l’état de la session toutes les minutes, puis termine l’activité à la fin de la session.
  - Le serveur réutilise la clé `APNS_*` des notifications avec le sujet `<APNS_TOPIC>.push-type.liveactivity` : il n’y a rien d’autre à configurer. Points d’accès : `/api/v1/account/live-activities` (jeton d’une activité) et `/api/v1/account/live-activities/start-tokens` (jeton de démarrage).
- **Siri et Raccourcis** : « Lancer la charge avec EV App » et « Arrêter la charge avec EV App ». Siri demande la borne si besoin, choisit le connecteur où le véhicule est branché (ou le seul libre), puis lance la charge avec le badge par défaut du compte. Si le compte n’a aucun badge actif, Siri demande de passer la carte sur le lecteur de la borne.

## Cartes de recharge

1. L’administrateur active la vente dans **Cartes de recharge** du tableau de bord (prix, envoi postal ou remise en main propre). Le compte Stripe de l’espace doit être connecté.
2. Le conducteur commande et paie dans **Ma carte de recharge**, sur le tableau de bord. L’application y renvoie depuis l’onglet Badges.
3. L’exploitant associe une carte physique à la commande : identifiant RFID et, si possible, numéro imprimé. La carte reste refusée par les bornes. Le conducteur est prévenu.
4. Le conducteur active la carte dans l’onglet Badges, en la scannant ou en saisissant son numéro.

Seul le conducteur qui a commandé la carte peut l’activer : connaître un numéro ne suffit pas à prendre la carte d’un autre.

## Limite du passe Wallet NFC

Un passe Wallet NFC transmet une donnée chiffrée par le protocole VAS d’Apple. Il **n’émule pas l’UID d’une carte RFID** : une borne dont le lecteur lit seulement cet UID ne le reconnaîtra pas. Vérifiez la compatibilité de vos lecteurs avant d’annoncer cette fonction.

## Compte de démonstration (Debug uniquement)

Sur l’écran « Application non configurée », choisissez **Continuer avec le compte de démonstration**, ou lancez l’application avec l’argument `-demoAccount` (`-demoGuest` pour le parcours sans compte). Le dossier `Demo/` est compilé uniquement en Debug. CarPlay s’affiche dans Simulator par **I/O → External Displays → CarPlay**.

## Tests

```sh
xcodebuild test -project "EV App.xcodeproj" -scheme "EV App" -parallel-testing-enabled NO \
  -destination 'platform=iOS Simulator,name=iPhone 17 Pro'
```

- `EV AppTests` : validation de la configuration, QR codes, badges, et décodage de réponses réelles du serveur (`Fixtures/`, enregistrées par `AppContractFixtureTests` côté serveur).
- `LiveServerTests` : parcours complet contre un vrai serveur et une borne. Ignoré sauf si `TEST_RUNNER_EV_LIVE_API_URL` et les variables `EV_LIVE_*` associées sont définies.
- `EV AppUITests` : parcours de démonstration et captures de `screenshots/ios`.

## Licence

Distribué sous la [licence d’attribution Codetics](../LICENSE). L’écran **À propos** affiche l’attribution exigée : ne la retirez pas.
