# Observabilité · Prometheus, Grafana et corrélation JSON · B17 (D-12 à D-14)

## 1. Métriques et sondes (D-12)

- **Gateway (`:8090`)**, **`tax-service` (`:8091`)**, **`payment-service` (`:8092`)** : `/actuator/health` et `/actuator/prometheus`.
- **Cœur Jakarta EE (`:9990`)** et **`notification-service` (`:9990`)** : `/health/ready` et `/metrics` (WildFly MicroProfile).
- **Broker Artemis (`:8161`)** : `/metrics`.

Configuration Prometheus : [prometheus.yml](../../infra/prometheus/prometheus.yml).

## 2. Tableau de bord Grafana (D-13)

Provisionné automatiquement via [municity-overview.json](../../infra/grafana/provisioning/dashboards/municity-overview.json) :
1. **Débit HTTP Gateway (req/s)** (`http_server_requests_seconds_count`)
2. **Latence p95 HTTP (s)** (`histogram_quantile(0.95, ...)`)
3. **Taux d'erreurs HTTP 5xx (req/s)**
4. **Profondeur des files JMS Artemis & disponibilité (`up`)**

## 3. Traçabilité HTTP → JMS par `X-Correlation-ID` (D-14)

1. Envoyer une requête avec un identifiant explicite via la Gateway :
   ```powershell
   curl.exe -i -H "X-Correlation-ID: trace-demo-b17" http://127.0.0.1:8090/municity/
   ```
2. Retrouver le même identifiant dans les journaux JSON de la Gateway, du cœur et de `notification-service` :
   ```powershell
   docker compose logs gateway notification-service | Select-String "trace-demo-b17"
   ```
3. **Simuler une panne** (ex. `docker compose stop tax-service`) et observer dans Grafana la baisse de `up{job="municity-tax-service"}` à `0` et la hausse des erreurs `5xx`.

## 4. Vérification locale

```powershell
node --test infra/observability/tests/verify-observability.mjs
```
