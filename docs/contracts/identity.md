# Identité et sécurité · Contrat B02

Ce contrat définit l’identité distribuée de **MuniCity** autour de Keycloak, de la Gateway (`/api/v1`) et du cœur Jakarta EE.

## 1. Realm, jeton et identifiants

- **Realm Keycloak** : `municity`
- **Algorithme** : OIDC / JWT signé (`RS256`), validation de signature, d’expiration (`exp`) et d’audience (`aud`).
- **Audiences attendues** :
  - `municity-core` pour les appels vers le cœur Jakarta EE.
  - `municity-api` pour les appels transitant par la Gateway (`/api/v1/**`) vers `tax-service`, `payment-service` et `notification-service`.
  - Clients techniques (`client_credentials`) séparés des clients utilisateurs pour les appels service-à-service (ex. : `core-service-client`, `payment-service-client`).
- **Séparation `sub` / `citizenId`** :
  - `sub` : identifiant externe stable et opaque fourni par Keycloak (UUID).
  - `citizenId` : identifiant métier opaque du citoyen dans MuniCity (ex. `cit-42`), distinct de `sub` et jamais remplacé par un numéro de CIN.
  - Le mapping `sub` ↔ `citizenId` est conservé côté identité/cœur et exposé dans les claims ou résolu via le profil authentifié.

## 2. Les sept rôles du système

| Rôle Keycloak | Périmètre principal | Accès B02 / API |
|---|---|---|
| `CITOYEN` | Usager du portail | Ses propres rendez-vous, demandes, avis de taxes, paiements et notifications. |
| `AGENT_GUICHET` | Agent d’accueil en annexe | Réservations et suivi de son annexe. |
| `INSTRUCTEUR` | Instruction des dossiers | Consultation des dossiers assignés, proposition de décision, contrôle d’éligibilité fiscale. |
| `RESPONSABLE_SERVICE` | Validation métier et délégations | Signature des décisions, gestion des délégations, clôture d’annexe. |
| `REGISSEUR` | Encaissement et quittances | Consultation des avis à encaisser, création de paiements au guichet, édition de quittances, remboursements. |
| `TECHNICIEN_VOIRIE` | Voirie et interventions techniques | Consultation et suivi des interventions techniques sur le domaine public et les annexes. |
| `ADMIN` | Administration et gestion fiscale | Administration du système, gestion des référentiels, assiettes et émission annuelle des avis de taxes, supervision. |

## 3. En-têtes obligatoires et traçabilité

- `Authorization: Bearer <jwt>` : obligatoire sur toute route protégée.
- `X-Correlation-ID` : propagé sur tous les appels HTTP, messages JMS (`correlationId`) et journaux JSON. Si absent en entrée de la Gateway, celle-ci génère un UUID v4 et le propage.

## 4. Exemple valide (claims décodés)

Voir [identity-claims.json](examples/b02/identity-claims.json) :

```json
{
  "sub": "550e8400-e29b-41d4-a716-446655440042",
  "aud": ["municity-core", "municity-api"],
  "citizenId": "cit-42",
  "email": "citoyen@example.test",
  "email_verified": true,
  "realm_access": {
    "roles": ["CITOYEN"]
  },
  "exp": 1791200000
}
```

## 5. Erreurs et comportement en cas de répétition

| Code HTTP | Code erreur | Cas déclencheur | Comportement |
|---|---|---|---|
| `401 Unauthorized` | `UNAUTHORIZED` | Jeton absent, signature invalide, audience absente ou jeton expiré. | Refus immédiat ; aucune donnée métier exposée. |
| `403 Forbidden` | `FORBIDDEN` | Jeton valide mais rôle insuffisant, ou tentative d’accès au `citizenId` d’un autre foyer. | Refus tracé avec `X-Correlation-ID` (sans trace technique). |
| `429 Too Many Requests` | `RATE_LIMIT_EXCEEDED` | Dépassement de 100 requêtes/minute/utilisateur à la Gateway. | Retourner `Retry-After` en secondes. |

- **Idempotence** : les appels de lecture (`GET`) et les refus (`401`/`403`) sont sans effet de bord en cas de répétition.
- **Sécurité des erreurs** : ne jamais exposer de jeton, mot de passe, secret ou stack trace dans la réponse JSON (voir [error-401.json](examples/b02/error-401.json) et [error-403.json](examples/b02/error-403.json)).

