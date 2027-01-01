# Taxes et éligibilité fiscale · Contrat B02

Ce contrat définit l’API exposée par `tax-service` derrière la Gateway sous le préfixe `/api/v1`, notamment le contrôle d’éligibilité fiscale consommé par le cœur Jakarta EE avant toute autorisation commerciale.

## 1. Conventions communes

- **Fuseau horaire** : `Africa/Casablanca` pour l’affichage ; instants transmis en RFC 3339 / ISO 8601 avec décalage (`+01:00`) ou `Z`.
- **Montants** : décimaux en dirhams marocains (`MAD`), format numérique JSON à 2 décimales ou chaîne décimale documentée, jamais en flottant binaire approximatif côté serveur (`BigDecimal`).
- **Corrélation** : propager `X-Correlation-ID` dans les en-têtes HTTP et les logs JSON.

## 2. Contrôle d’éligibilité fiscale

```http
GET /api/v1/taxpayers/{citizenId}/eligibility
Authorization: Bearer <jwt>
X-Correlation-ID: demo-001
```

### Droits d’accès

- `CITOYEN` : uniquement pour son propre `citizenId` (sinon `403`).
- `INSTRUCTEUR`, `RESPONSABLE_SERVICE`, `ADMIN`, ou client technique autorisé (`core-service-client`) : autorisé pour l’instruction d’un dossier.
- Tout autre rôle ou jeton invalide : `403` / `401`.

### Réponse valide (`200 OK`)

Voir [eligibility-eligible.json](examples/b02/eligibility-eligible.json) et [eligibility-ineligible.json](examples/b02/eligibility-ineligible.json) :

```json
{
  "citizenId": "cit-42",
  "eligible": true,
  "reason": "CLEAR",
  "checkedAt": "2026-10-08T10:15:00+01:00"
}
```

| Champ | Type | Valeurs / sens |
|---|---|---|
| `citizenId` | `string` | Identifiant métier opaque du contribuable. |
| `eligible` | `boolean` | `true` si aucune dette fiscale bloquante, `false` sinon. |
| `reason` | `string` | `CLEAR` (à jour), `UNPAID_TAX_NOTICE` (avis impayé échu), `UNKNOWN_TAXPAYER` (contribuable inconnu). |
| `checkedAt` | `string` (date-time) | Instant du contrôle au format ISO 8601 avec décalage. |

### Règle métier RM-04 · Seuil exact des 12 mois

- **Impayé ≤ 12 mois** (y compris **exactement 12 mois** après la date d’échéance) : `eligible: true`, `reason: "CLEAR"`. Des majorations de retard peuvent s’appliquer sur l’avis, mais l’autorisation commerciale n’est pas bloquée.
- **Impayé > 12 mois** (strictement supérieur à 12 mois après la date d’échéance) : `eligible: false`, `reason: "UNPAID_TAX_NOTICE"`. Le cœur doit bloquer la délivrance de l’autorisation commerciale.
- **Cohérence du DTO** : `eligible: true` impose `reason: "CLEAR"` ; `eligible: false` impose `reason` dans `{"UNPAID_TAX_NOTICE", "UNKNOWN_TAXPAYER"}`.

## 3. Répétition et indisponibilité

- **Répétition (`GET`)** : opération strictement idempotente et sans effet de bord.
- **Service indisponible (`503 Service Unavailable`)** : voir [error-503.json](examples/b02/error-503.json).
  - Le cœur **ne doit pas** délivrer une autorisation commerciale par défaut en cas d’indisponibilité de `tax-service`.
  - Le cœur suspend la décision (statut d’attente) et permet une reprise ultérieure dès que le service répond.

## 4. Erreurs normalisées

| Code HTTP | Code erreur | Cas |
|---|---|---|
| `401` | `UNAUTHORIZED` | Jeton manquant, expiré ou invalide. |
| `403` | `FORBIDDEN` | Accès non autorisé au `citizenId` demandé. |
| `404` | `TAXPAYER_NOT_FOUND` | Aucun dossier fiscal associé à ce `citizenId` lorsque requis. |
| `503` | `SERVICE_UNAVAILABLE` | Base ou service fiscal momentanément indisponible. |

