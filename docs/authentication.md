# Authentification

L’installation utilise une adresse publique de tableau de bord. Next.js transmet les cookies et les en-têtes nécessaires au serveur Java privé. Les secrets des fournisseurs de connexion restent sur le serveur.

## Comptes et espaces

La connexion par mot de passe exige l’identifiant de l’espace client. Les sessions utilisent des valeurs aléatoires opaques ; seules leurs empreintes SHA-256 sont conservées en base. Les cookies sont protégés par `HttpOnly`, `Secure` en production et `SameSite=Lax`.

Les nouveaux mots de passe utilisent PBKDF2. La vérification d’anciens mots de passe BCrypt reste disponible. Les liens de vérification d’adresse et de réinitialisation sont utilisables une seule fois pendant trente minutes.

Les rôles administrateur, exploitant, lecteur, gestionnaire de flotte et conducteur sont distincts des rôles de marché OCPI. Les utilisateurs et espaces désactivés sont contrôlés à chaque authentification. Une modification des droits, une déconnexion globale ou une réinitialisation du mot de passe révoque les sessions concernées.

La création publique d’un espace exige `WORKSPACE_SIGNUP_ENABLED=true`, l’activation des courriels et un serveur SMTP. Le compte administrateur créé doit vérifier son adresse avant la connexion. L’inscription libre de conducteurs est distincte : elle exige `SIGNUP_ENABLED=true` et l’espace cible `PUBLIC_TENANT`.

## Fournisseurs facultatifs

| Fournisseur | Variables d’environnement | Adresse de retour |
| --- | --- | --- |
| Google | `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | `/login/oauth2/code/google` |
| Microsoft | `MICROSOFT_CLIENT_ID`, `MICROSOFT_CLIENT_SECRET`, `MICROSOFT_TENANT_ID` | `/login/oauth2/code/microsoft` |
| Apple | `APPLE_CLIENT_ID`, puis `APPLE_TEAM_ID`, `APPLE_KEY_ID`, `APPLE_PRIVATE_KEY` (ou `APPLE_CLIENT_SECRET`) | `/login/oauth2/code/apple` |

Enregistrez l’adresse de retour complète sous `APP_PUBLIC_URL` chez chaque fournisseur. Un fournisseur non configuré n’apparaît pas à la connexion. Spring Security contrôle l’état OAuth ainsi que la signature, l’émetteur, l’audience, la validité et le nonce des jetons OIDC. Google et Microsoft utilisent PKCE.

Microsoft exige l’identifiant UUID d’un annuaire Entra précis. Une identité Microsoft sans adresse électronique vérifiée doit être associée depuis un compte déjà authentifié.

Le secret client Apple est un JWT signé ES256 qui expire au plus tard après six mois. Avec `APPLE_TEAM_ID` (10 caractères), `APPLE_KEY_ID` (10 caractères) et `APPLE_PRIVATE_KEY`, le serveur signe lui-même ce JWT, valable 150 jours, et le renouvelle tous les 30 jours. `APPLE_PRIVATE_KEY` contient la clé `.p8` au format PEM (les `\n` sont acceptés) ou le chemin du fichier. Conservez-la hors du dépôt. Un `APPLE_CLIENT_SECRET` fixe reste accepté si ces trois variables sont absentes, mais vous devez alors le renouveler avant expiration. Apple n’envoie le nom de l’utilisateur qu’à la première connexion, dans le champ `user` du formulaire : le serveur le lit pour remplir le profil. Configurez une adresse de retour HTTPS, `COOKIE_SECURE=true` et `OAUTH_COOKIE_SAME_SITE=none` pour le cookie temporaire OAuth : Apple renvoie une requête POST depuis un autre site. Le profil HTTP local ne valide pas ce parcours Apple réel.

Les applications mobiles iOS et Android se connectent aujourd’hui par adresse et mot de passe uniquement : la connexion Apple, Google ou Microsoft n’y est pas encore proposée.

## Association d’un compte externe

Une identité externe est identifiée par son émetteur et son sujet. Une adresse électronique identique ne suffit pas à associer deux comptes. Connectez-vous d’abord, puis utilisez **Mon compte → Associer**. Le retour du fournisseur vérifie que la session d’origine est toujours valide.

L’inscription publique via un fournisseur exige l’activation explicite de l’inscription, l’espace `PUBLIC_TENANT` et une adresse vérifiée. Elle crée uniquement un conducteur. Le fournisseur ne choisit ni l’espace ni le rôle.

## Requêtes du navigateur

Les modifications exigent le jeton CSRF obtenu par `GET /api/v1/auth/csrf`, avec le cookie correspondant. Le mandataire Next.js contrôle aussi l’origine de la requête.

Deux routes ont une protection distincte : le retour Apple, contrôlé par l’état OAuth et le nonce, et la notification Stripe, contrôlée par sa signature. Ces exceptions ne désactivent pas la protection CSRF des autres routes.

Le suivi public d’une recharge utilise un secret aléatoire propre à la session, envoyé dans `X-Charge-Token`. Ce secret est conservé dans la mémoire de session du navigateur et ne permet pas de se connecter au tableau de bord.
