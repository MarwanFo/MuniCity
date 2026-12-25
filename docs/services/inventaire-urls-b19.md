# Inventaire des URL, OpenAPI, WSDL et guide de transfert · B19

Ce document permet au binôme (Rôle A) de vérifier tous les points d'entrée des services B, reproduire la panne SOAP RM-03 et retrouver une quittance PDF.

## 1. Inventaire des URL (via Gateway `:8090` et services)

| Composant | URL Gateway / Locale | Description |
|---|---|---|
| Portail Cœur (A) | `http://127.0.0.1:8090/municity/` | Portail citoyen routé par la Gateway |
| Taxes API & UI (B09/B10) | `http://127.0.0.1:8090/api/v1/taxes/ui/` | Interface web + `/api/v1/taxes/**` + `/api/v1/taxpayers/{id}/eligibility` |
| OpenAPI Taxes (B09) | `http://127.0.0.1:8090/api/v1/taxes/openapi` | Spécification OpenAPI JSON (`swagger-ui.html` disponible) |
| Paiements API & UI (B14/B15) | `http://127.0.0.1:8090/api/v1/payments/ui/` | Écran régisseur + `/api/v1/payments/**` |
| Notifications API & WS (B16) | `http://127.0.0.1:8090/api/v1/notifications` & `ws://127.0.0.1:8090/ws/notifications` | Historique paginé + temps réel |
| WSDL Registre National (B12) | `http://127.0.0.1:8095/ws/registry?wsdl` | Contrat SOAP JAX-WS (`registry-simulator`) |
| Keycloak (B04) | `http://127.0.0.1:8180/realms/municity` | Fournisseur OIDC |
| MailHog UI (B03/B06) | `http://127.0.0.1:8025/` | Boîte de réception SMTP locale |
| Prometheus & Grafana (B17) | `http://127.0.0.1:9090/` & `http://127.0.0.1:3000/` | Métriques et tableau de bord |

## 2. Procédure de transfert : panne SOAP → reprise → quittance PDF (pour A)

1. **Couper le simulateur SOAP** :
   ```powershell
   docker compose stop registry-simulator
   ```
2. **Calculer une exonération RM-03** (`POST /api/v1/payments/exemptions/calculate` avec `referenceId: "demo-soap-01"`, `householdId: "foy-42"`, `baseAmountMad: 400.00`) → retourne **`202 Accepted`** avec `status: "EN_ATTENTE_REGISTRE_NATIONAL"`.
3. **Relancer le simulateur SOAP et déclencher la reprise** :
   ```powershell
   docker compose start registry-simulator
   # Recalcul planifié automatique ou appel explicite : POST /api/v1/payments/exemptions/recalculate
   ```
   `GET /api/v1/payments/exemptions/demo-soap-01` passe à `CALCULATED` (`exemptionAppliedMad: 200.00`, `netAmountMad: 200.00`).
4. **Encaisser et télécharger la quittance PDF** :
   - `POST /api/v1/payments` avec `Idempotency-Key` et `referenceId: "demo-soap-01"` → retourne `201 Created` (`amount: 200.00`, `receiptNumber: "QUIT-2026-..."`).
   - `GET /api/v1/payments/{paymentId}/receipt.pdf` → télécharge la quittance PDF signée `%PDF-`.
