# Paiements et quittances · Contrat B02

Ce contrat définit les échanges HTTP/JSON de `payment-service` derrière la Gateway sous `/api/v1`, avec garantie d’idempotence et contrôle serveur des montants.

## 1. Création d’un paiement

```http
POST /api/v1/payments
Authorization: Bearer <jwt>
Idempotency-Key: 9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d
X-Correlation-ID: demo-001
Content-Type: application/json
```

### Corps de requête valide

Voir [payment-request.json](examples/b02/payment-request.json) :

```json
{
  "referenceId": "avis-2026-0042",
  "citizenId": "cit-42",
  "method": "CARD_SIMULATED",
  "currency": "MAD"
}
```

> **Règle de sécurité** : le client ne fixe jamais le montant final à payer. `payment-service` interroge le service propriétaire (ex. `tax-service` ou le cœur) pour contrôler le montant dû côté serveur.

### Droits d’accès

- `CITOYEN` : uniquement pour ses propres dossiers (`citizenId` du jeton), méthodes `CARD_SIMULATED` ou `MOBILE_SIMULATED`.
- `REGISSEUR` : encaissement au guichet (`CASH`, `CARD_SIMULATED`, `MOBILE_SIMULATED`).
- Tout autre rôle ou accès au dossier d’un autre citoyen : `403 Forbidden`.

### Réponse valide (`201 Created` ou `200 OK` en cas de rejeu idempotent)

Voir [payment-response.json](examples/b02/payment-response.json) :

```json
{
  "paymentId": "pay-1001",
  "referenceId": "avis-2026-0042",
  "citizenId": "cit-42",
  "amount": 250.00,
  "currency": "MAD",
  "method": "CARD_SIMULATED",
  "status": "PAID",
  "receiptNumber": "QUIT-2026-000101",
  "paidAt": "2026-10-08T11:00:00+01:00"
}
```

| Champ | Type | Valeurs / sens |
|---|---|---|
| `paymentId` | `string` | Identifiant opaque du paiement. |
| `referenceId` | `string` | Référence du dossier ou de l’avis réglé. |
| `citizenId` | `string` | Identifiant métier du citoyen. |
| `amount` | `number` | Montant en MAD calculé et vérifié côté serveur (`> 0`). |
| `currency` | `string` | `MAD`. |
| `method` | `string` | `CASH`, `CARD_SIMULATED`, `MOBILE_SIMULATED`. |
| `status` | `string` | `PENDING`, `EN_ATTENTE_REGISTRE_NATIONAL`, `PAID`, `FAILED`, `REFUNDED`. |
| `receiptNumber` | `string \| null` | Numéro unique de quittance ; obligatoire (non vide) lorsque `status = PAID`, `null` sinon. |
| `paidAt` | `string \| null` | Instant ISO 8601 avec décalage (`+01:00` ou `Z`) ; obligatoire lorsque `status = PAID`, `null` sinon. |

### Règle métier RM-03 · Statut `EN_ATTENTE_REGISTRE_NATIONAL`

Lorsque le calcul d’exonération (F-23 / RM-03) nécessite la consultation SOAP du registre national et que celui-ci dépasse le délai (timeout) ou est indisponible (circuit breaker après reprises bornées) :

- Le dossier/paiement passe au statut `EN_ATTENTE_REGISTRE_NATIONAL` (réponse `202 Accepted` à la création ou `200 OK` sur `GET /api/v1/payments/{id}`), avec `receiptNumber: null` et `paidAt: null` (voir [payment-pending-registry.json](examples/b02/payment-pending-registry.json)).
- Un recalcul planifié interroge ultérieurement le registre et applique le plafond annuel par foyer de façon transactionnelle sans double exonération avant de finaliser le paiement.

## 2. Consultation d’un paiement

```http
GET /api/v1/payments/{id}
Authorization: Bearer <jwt>
X-Correlation-ID: demo-001
```

Retourne la même structure que ci-dessus (`200 OK`), ou `404` si inexistant, ou `403` si le paiement appartient à un autre citoyen.

## 3. Comportement en cas de répétition et erreurs

- **`Idempotency-Key` obligatoire** sur `POST /api/v1/payments` (`400 Bad Request` si absent).
- **Rejeu identique** (même `Idempotency-Key`, même utilisateur, même charge utile) : retourne le paiement déjà créé (`200 OK`) sans créer de second paiement ni de seconde quittance.
- **Conflit d’idempotence ou dossier déjà réglé (`409 Conflict`)** : même `Idempotency-Key` avec une charge utile différente, ou tentative de payer un dossier déjà soldé (voir [error-409.json](examples/b02/error-409.json)).

| Code HTTP | Code erreur | Cas |
|---|---|---|
| `400` | `VALIDATION_ERROR` | `Idempotency-Key` manquant ou corps JSON invalide. |
| `401` | `UNAUTHORIZED` | Jeton absent, invalide ou expiré. |
| `403` | `FORBIDDEN` | Accès interdit au dossier ou méthode réservée au régisseur. |
| `404` | `PAYMENT_NOT_FOUND` | Paiement ou référence inconnue. |
| `409` | `IDEMPOTENCY_CONFLICT` / `ALREADY_PAID` | Clé réutilisée avec un autre corps ou référence déjà réglée. |
| `503` | `SERVICE_UNAVAILABLE` | Service propriétaire indisponible pour vérifier le montant dû. |

