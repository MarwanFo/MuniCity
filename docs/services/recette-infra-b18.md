# Recette d’infrastructure et jeux de démonstration · B18

Ce document décrit le démarrage à froid reproductible, la réexécution idempotente des données fictives (alignées sur les identifiants du cœur `A`) et la vérification des droits sans secret versionné.

## 1. Démarrage à froid sur un poste vierge

```powershell
# 1. Générer .env avec des secrets aléatoires locaux (jamais commité)
powershell -ExecutionPolicy Bypass -File infra/demo/bootstrap-demo.ps1

# 2. Démarrer l'infrastructure
docker compose up -d --wait

# 3. Injecter les jeux de démonstration idempotents (alignés avec cit-42, cit-99, foy-42)
Get-Content infra/demo/seed-taxes.sql | docker exec -i municity-postgres-taxes psql -U municity_tax -d municity_taxes
Get-Content infra/demo/seed-payments.sql | docker exec -i municity-postgres-payments psql -U municity_pay -d municity_payments
```

## 2. Seconde exécution et persistance

- Réexécuter `seed-taxes.sql` et `seed-payments.sql` ne crée **aucun doublon** (`ON CONFLICT ... DO NOTHING`).
- `docker compose down && docker compose up -d --wait` conserve les volumes nommés (`postgres_core_data`, `postgres_notifications_data`, `postgres_taxes_data`, `artemis_data`, `consul_data`).

## 3. Contrôles régisseur et appels techniques

- **Régisseur (`regisseur.demo`)** : peut encaisser en `CASH` et rembourser (`POST /api/v1/payments`), mais la Gateway et le cœur lui refusent l’accès aux pièces justificatives (`403`).
- **Appels techniques (`core-service-client`, `payment-service-client`)** : utilisent `client_credentials` avec le rôle `SERVICE_INTERNE` sur `municity-api`.

## 4. Test automatisé

```powershell
node --test infra/demo/tests/verify-demo-infra.mjs
```
