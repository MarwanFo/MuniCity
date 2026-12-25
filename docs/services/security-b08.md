# Sécurité distribuée, RBAC et limitation de débit · B08

Ce module applique les exigences **S-01, S-03 à S-08, S-13 et S-14** au niveau de la Gateway et de Keycloak.

## 1. Validation JWT (S-01, S-03, S-04)

Sur `/api/v1/**` et `/ws/notifications/**`, `GatewaySecurityConfig` valide :
1. **Signature RS256** via le JWKS Keycloak (`KEYCLOAK_JWKS_URI`).
2. **Expiration (`exp`)** et `nbf` via `JwtTimestampValidator`.
3. **Audience (`aud`)** devant contenir `municity-api`.

Les clients techniques (`core-service-client`, `payment-service-client`) utilisent le flux `client_credentials` et reçoivent le rôle client `SERVICE_INTERNE` sur `municity-api` (séparés des comptes utilisateurs).

## 2. Contrôle d’accès et propagation sécurisée (S-06 à S-08)

`RbacAndIdentityFilter` :
- **Supprime** tout en-tête `X-Auth-Sub`, `X-Auth-Citizen-Id`, `X-Auth-Roles` envoyé par un client externe avant authentification (anti-usurpation).
- **Contrôle les droits** par route et par propriété :
  - `/api/v1/taxpayers/{citizenId}/**` : `CITOYEN` autorisé uniquement si `citizenId` du jeton correspond à `{citizenId}` (sinon **`403`**) ; `INSTRUCTEUR`, `RESPONSABLE_SERVICE`, `ADMIN` et `SERVICE_INTERNE` autorisés.
  - `/api/v1/taxes/**` : personnel habilité ou `CITOYEN` en lecture (`GET`).
  - `/api/v1/payments/**` : `CITOYEN`, `REGISSEUR`, `ADMIN`, `SERVICE_INTERNE` (tout autre rôle reçoit **`403`**).
- **Propage** l’identité vérifiée (`X-Auth-Sub`, `X-Auth-Citizen-Id`, `X-Auth-Roles`) aux microservices aval afin qu’ils filtrent les champs selon le rôle (S-08).

## 3. Limitation de débit (S-14)

`RateLimitFilter` applique une fenêtre de **60 secondes** limitée à **100 requêtes par minute et par utilisateur authentifié** (`sub`), de manière indépendante d’un utilisateur à l’autre :
- La **101ᵉ requête** retourne **`429 Too Many Requests`** (`RATE_LIMIT_EXCEEDED`) avec l’en-tête `Retry-After`.
- Les compteurs sont isolés par utilisateur (`user:<sub>`) : un second utilisateur conserve son propre quota de 100 requêtes.

## 4. Mots de passe, verrouillage, HTTPS et cookies (S-05, S-13)

- **Keycloak (B04)** : politique `length(12)` et verrouillage après `5` échecs (`bruteForceProtected: true`, `failureFactor: 5`).
- **En-têtes de sécurité (`SecurityHeadersFilter`)** : `Strict-Transport-Security`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`.
- **HTTPS local (certificat auto-signé S-13)** : activer TLS sur la Gateway via les variables Spring Boot standard (`SERVER_SSL_ENABLED=true`, `SERVER_SSL_KEY_STORE=...`, `SERVER_SSL_KEY_STORE_PASSWORD=...`) avec cookies `HttpOnly`, `Secure` et `SameSite=Lax`.

## 5. Comptes de démonstration par rôle

Le script [provision-demo-accounts.sh](../../infra/keycloak/provision-demo-accounts.sh) crée un compte par rôle (`citoyen.demo`, `citoyen2.demo`, `guichet.demo`, `instructeur.demo`, `voirie.demo`, `regisseur.demo`, `responsable.demo`, `admin.demo`) sans mot de passe versionné (`DEMO_ROLE_PASSWORD` fourni à l’exécution).

## 6. Vérification locale (`401`, `403`, `429` et indépendance)

```powershell
mvn -f gateway/pom.xml -B -ntp clean verify
```

