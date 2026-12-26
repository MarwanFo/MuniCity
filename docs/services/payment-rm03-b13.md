# Calcul d’exonérations et résilience · B13 (F-23, RM-03)

Ce module implémente le calcul d’exonération RM-03 dans `services/payment-service`, avec plafond annuel par foyer, verrouillage transactionnel, circuit breaker Resilience4j et recalcul planifié.

Le calcul et la relance manuelle sont réservés aux rôles `REGISSEUR`, `ADMIN` et `SERVICE_INTERNE`, car le calcul fournit le montant de base et le foyer. Le citoyen peut consulter sa propre exonération et régler le montant calculé.

## 1. Barème provisoire (données de test)

- `SOCIAL_AID` : `50 %`
- `DISABILITY` : `40 %`
- `LOW_INCOME` : `25 %`
- `STANDARD` / `UNKNOWN` : `0 %`
- **Plafond annuel par foyer** : `1000,00 MAD` par `(householdId, fiscalYear)`, réinitialisé à chaque nouvel exercice.

## 2. Résilience et statut `EN_ATTENTE_REGISTRE_NATIONAL`

- `RegistryGateway` applique `@Retry` (`2` tentatives) et `@CircuitBreaker("nationalRegistry")` sur `NationalRegistrySoapClient`.
- En cas de panne ou timeout SOAP, `POST /api/v1/payments/exemptions/calculate` retourne **`202 Accepted`** avec `status: "EN_ATTENTE_REGISTRE_NATIONAL"` sans consommer le plafond.
- `@Scheduled` (`recalculatePending`) relance les dossiers en attente (maximum `5` tentatives) et applique le plafond de façon atomique (`PESSIMISTIC_WRITE`) sans double exonération.

## 3. Réponses réelles pour le rôle A

### Cas calculé (`200 OK`)

```json
{
  "referenceId": "dem-2026-01",
  "citizenId": "cit-42",
  "householdId": "foy-42",
  "fiscalYear": 2026,
  "baseAmountMad": 1200.00,
  "exemptionAppliedMad": 600.00,
  "netAmountMad": 600.00,
  "registryCategory": "SOCIAL_AID",
  "status": "CALCULATED"
}
```

### Cas panne SOAP (`202 Accepted`)

```json
{
  "referenceId": "dem-2026-02",
  "citizenId": "cit-42",
  "householdId": "foy-42",
  "fiscalYear": 2026,
  "baseAmountMad": 400.00,
  "exemptionAppliedMad": 0.00,
  "netAmountMad": 400.00,
  "registryCategory": null,
  "status": "EN_ATTENTE_REGISTRE_NATIONAL"
}
```

## 4. Vérification (`RM03Test`)

```powershell
mvn -f services/payment-service/pom.xml -B -ntp clean verify
```

