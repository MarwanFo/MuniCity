# Remboursements, rapprochement et outbox fiable · B15 (F-24)

## 1. Remboursements plafonnés (`POST /api/v1/payments/{id}/refund`)

- Réservé aux rôles `REGISSEUR` / `ADMIN`, avec `Idempotency-Key` obligatoire.
- Vérifie `amountMad <= remainingRefundableMad` (`amountMad - refundedAmountMad`). Tout dépassement renvoie **`409 REFUND_EXCEEDS_PAID`**.
- Lorsque la totalité du montant payé est remboursée, le paiement passe au statut `REFUNDED`.

## 2. Rapprochement journalier (`GET /api/v1/payments/reconciliation?date=YYYY-MM-DD`)

- Agrège sur le fuseau `Africa/Casablanca` : `totalCollectedMad` (et détail par mode `CASH`, `CARD_SIMULATED`, `MOBILE_SIMULATED`), `totalRefundedMad` et `netBalanceMad`.

## 3. Notification fiable `TaxPaid` (`payment_outbox_event`)

- Chaque encaissement d'avis fiscal enregistre un événement `TaxPaid` avec l'UUID de l'avis dans la même transaction. Les frais de dossier sans avis ne produisent aucun règlement fiscal.
- Le service appelle `POST /api/v1/taxes/notices/{id}/pay` sur le réseau interne et vérifie l'identifiant et le statut `PAID` avant de marquer l'événement comme envoyé. Un échec est réessayé dans la limite de cinq tentatives.
- `PaymentOutboxService.dispatchPending()` suit `attempts` et `last_error`, passe à `SENT` après publication et reste idempotent en cas de rejeu.

## 4. Vérification (`RefundAndReconciliationTest`)

```powershell
mvn -f services/payment-service/pom.xml -B -ntp clean verify
```

