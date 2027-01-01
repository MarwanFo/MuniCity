# Notes de version · MuniCity v0.2.0 (S6 — B15)

Version coordonnée avec le binôme (A15/A16 + B14/B15) pour la livraison `develop` → `main` et le tag `v0.2.0`.

## Nouveautés (Bloc B)

- **Registre national SOAP & RM-03 (B12–B13)** : `services/registry-simulator` (WSDL `/ws/registry?wsdl`) et calcul d'exonérations transactionnel dans `services/payment-service` avec plafond annuel par foyer, circuit breaker Resilience4j, statut `EN_ATTENTE_REGISTRE_NATIONAL` et recalcul planifié (`RM03Test`).
- **Paiements, quittances PDF et régie (B14–B15)** :
  - `POST /api/v1/payments` avec `Idempotency-Key` et contrôle serveur du montant dû.
  - Quittance PDF numérotée (`GET /api/v1/payments/{id}/receipt.pdf`).
  - Remboursements plafonnés au montant payé, rapprochement journalier et outbox fiable `TaxPaid`.
  - Écran du régisseur `/api/v1/payments/ui/` conforme à `DESIGN_SYSTEM.md`.

## Points à coordonner avec A avant tag `v0.2.0`

1. Fusionner dans `develop` les PR B12 → B13 → B14 → B15 et A15 → A16.
2. Vérifier la CI verte sur `develop` (couverture ≥ 60 %, OWASP, Trivy).
3. Ouvrir la PR `develop` → `main` relue à deux, puis poser le tag `v0.2.0` après accord du binôme.

