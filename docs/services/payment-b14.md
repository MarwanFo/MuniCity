# Paiements, idempotence et quittances PDF · B14 (F-22, F-24)

Ce module implémente l’encaissement idempotent dans `services/payment-service`, le contrôle serveur du montant dû, les quittances PDF numérotées et l’écran du régisseur conforme à [DESIGN_SYSTEM.md](../../DESIGN_SYSTEM.md).

## 1. API et garantie d’idempotence

- **`POST /api/v1/payments`** (en-tête `Idempotency-Key` obligatoire) :
  - Contrôle les droits (`REGISSEUR` pour `CASH`/`CARD_SIMULATED`/`MOBILE_SIMULATED`, `CITOYEN` pour ses propres dossiers hors `CASH`).
  - Vérifie le montant dû côté serveur via `DueAmountClient` (`fee_assessment` ou `tax-service`).
  - Deux appels simultanés avec le même `Idempotency-Key` produisent **un seul** paiement (`payment_transaction`) et **une seule** quittance (`QUIT-<année>-<séquence>`).
  - Même clé avec un corps différent → **`409 IDEMPOTENCY_CONFLICT`**.
  - Référence déjà soldée avec une nouvelle clé → **`409 ALREADY_PAID`**.
- **`GET /api/v1/payments/{id}/receipt.pdf`** : génère la quittance PDF officielle (OpenPDF).
- **`/api/v1/payments/ui/`** : écran du régisseur (palette `.mc`, `annexe.svg`, FR/EN, `Idempotency-Key` conservée en cas de reprise réseau).

## 2. Vérification (`PaymentConcurrencyTest`)

```powershell
mvn -f services/payment-service/pom.xml -B -ntp clean verify
```

