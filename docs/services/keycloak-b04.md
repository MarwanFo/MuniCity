# Identité Keycloak initiale · B04

Ce module fournit le realm `municity` importable sans secret versionné, le thème de connexion aligné sur [DESIGN_SYSTEM.md](../../DESIGN_SYSTEM.md) et le script de provisionnement idempotent compatible avec la configuration OIDC du cœur Jakarta EE (A08).

## 1. Compatibilité avec le cœur (A08)

| Variable WildFly (A08) | Valeur B04 (développement local) |
|---|---|
| `MUNICITY_OIDC_ISSUER` | `http://127.0.0.1:8180/realms/municity` *(en HTTPS derrière la Gateway en B07)* |
| `MUNICITY_OIDC_CLIENT_ID` | `municity-core` |
| `MUNICITY_OIDC_CLIENT_SECRET` | Injecté via `.env.keycloak` (jamais dans Git) |
| `MUNICITY_PUBLIC_URL` | `http://127.0.0.1:8080/municity` *(ou `:8081/municity`)* |

- **Retour de connexion** : `<MUNICITY_PUBLIC_URL>/connexion`
- **Retour de déconnexion** : `<MUNICITY_PUBLIC_URL>/`
- **Claims exposés** :
  - `sub` : UUID technique Keycloak utilisé comme nom du principal (`callerNameClaim = "sub"`).
  - `groups` : tableau de chaînes contenant les rôles du realm (`callerGroupsClaim = "groups"`), présent dans `id_token`, `access_token` et `userinfo` (inclut `CITOYEN` ainsi que les rôles techniques par défaut de Keycloak).
  - `citizenId` : identifiant métier opaque (ex. `cit-42`), distinct de `sub`. Déclaré dans le **Declarative User Profile** de Keycloak 24 avec édition réservée à `admin` (`permissions.edit = ["admin"]`) afin d’empêcher toute usurpation par l’utilisateur.
  - `aud` : `municity-core` et/ou `municity-api` selon le client.

> **Point de coordination A08** : `municity-core` impose **PKCE (`S256`)** sur le flux Authorization Code. Vérifier lors de l’intégration A08 + B04 que le mécanisme Jakarta Security (Soteria/WildFly) transmet `code_challenge` et `code_verifier`.

## 2. Les sept rôles du realm (§4)

`ADMIN`, `AGENT_GUICHET`, `INSTRUCTEUR`, `TECHNICIEN_VOIRIE`, `REGISSEUR`, `RESPONSABLE_SERVICE`, `CITOYEN`.

Le rôle technique `SERVICE_INTERNE` est déclaré comme **rôle client** de `municity-api` pour les appels `client_credentials` (S-04).

## 3. Clients déclarés

| Client ID | Type / Flux | Usage |
|---|---|---|
| `municity-core` | Confidentiel · Authorization Code + PKCE (`S256`) | Connexion du portail WildFly |
| `municity-gateway` | Confidentiel · Authorization Code + PKCE (`S256`) | Entrée externe OIDC (B07) |
| `municity-api` | Resource server / bearer-only | Identifiant d’audience `/api/v1` |
| `core-service-client` | Confidentiel · `client_credentials` | Cœur → `tax-service` / `payment-service` |
| `payment-service-client` | Confidentiel · `client_credentials` | `payment-service` → `tax-service` / cœur |
| `municity-admin-client` | Confidentiel · `client_credentials` | Administration F-33 (séparé de la connexion) |

## 4. Politique de sécurité (S-05 / S-16)

- **Politique de mot de passe** : `length(12)` (12 caractères minimum).
- **Protection force brute** : verrouillage après `5` tentatives échouées (`failureFactor: 5`).
- **Durée des jetons d’accès** : `300 s` (5 minutes).
- **Aucun secret dans Git** : `realm-municity.json` ne contient ni `secret`, ni mot de passe. Les secrets sont injectés à l’exécution par [init-keycloak.sh](../../infra/keycloak/init-keycloak.sh).

## 5. Mapping `sub` ↔ `citizenId` pour le rôle A

Après exécution de `init-keycloak.sh`, le script affiche l’UUID réel du citoyen de démonstration :

```text
DEMO_CITIZEN_USERNAME=citoyen.demo
DEMO_CITIZEN_ID=cit-42
DEMO_CITIZEN_SUB=<uuid-généré-par-keycloak>
```

Le rôle A associe ce `DEMO_CITIZEN_SUB` à la colonne `sub_keycloak` de la table `citoyen` dans une base de test vierge (jamais de donnée fictive dans le WAR).

## 6. Démarrage et vérification

```powershell
Copy-Item infra/keycloak/.env.keycloak.example infra/keycloak/.env.keycloak
# Remplacer chaque valeur CHANGE_ME_* dans infra/keycloak/.env.keycloak
docker compose --env-file infra/keycloak/.env.keycloak -f infra/keycloak/docker-compose.keycloak.yml up -d --wait
node --test infra/keycloak/tests/verify-realm.mjs
```

> **Intégration Compose racine** : `infra/keycloak/docker-compose.keycloak.yml` est isolé pour éviter tout conflit avant la fusion de B03 dans `develop`. Il sera intégré au `docker-compose.yml` racine après validation de B03.

