# Passerelle API et découverte de services · B07

Ce module fournit l’unique point d’entrée externe de **MuniCity** (`gateway/`) avec **Spring Cloud Gateway**, **HashiCorp Consul** (découverte de services et configuration centralisée) et la propagation des en-têtes OIDC/corrélation.

## 1. Routage et limitation des ports exposés

Dans [docker-compose.gateway.yml](../../infra/compose/docker-compose.gateway.yml), **seul le port de la passerelle (`127.0.0.1:8090`)** est exposé vers l’hôte. Les microservices et Consul communiquent sur le réseau Docker `backend`.

| Route externe | Service cible | Notes |
|---|---|---|
| `/municity`, `/municity/**` | `municity-core` (`lb://municity-core` ou `http://core:8080`) | Préserve le contexte `/municity` et `X-Forwarded-*` pour OIDC (A08) |
| `/api/v1/taxpayers/**`, `/api/v1/taxes/**` | `tax-service` (`lb://tax-service`) | Taxes locales (B09/B10) |
| `/api/v1/payments/**` | `payment-service` (`lb://payment-service`) | Paiements et quittances (B14/B15) |
| `/api/v1/notifications/**` | `notification-service` (`lb://notification-service`) | Historique notifications (B16) |
| `/ws/notifications/**` | `notification-service` (`lb:ws://notification-service`) | WebSocket temps réel (B16) |
| Toute autre route | — | Retourne `404 Not Found` |

## 2. Découverte Consul et retrait d’instance indisponible

- **`query-passing: true`** dans `application.yml` : Consul ne retourne que les instances dont la sonde `/actuator/health` est `passing` (vérifiée toutes les `10s`).
- Dès qu’une instance tombe ou échoue à sa sonde, Consul la retire automatiquement des résultats de découverte, et Spring Cloud LoadBalancer cesse de la cibler.
- Si aucune instance saine n’est disponible, la Gateway retourne `503 Service Unavailable`.

## 3. Configuration centralisée (Consul KV)

- Clé Consul KV : `municity/gateway/data` (format YAML), initialisée par `consul-init` depuis [gateway-config.yml](../../infra/consul/gateway-config.yml).
- Importée via `spring.config.import: "optional:consul:${CONSUL_HOST}:${CONSUL_PORT}"`.

## 4. Corrélation et intégration OIDC (A08 / B04)

- **`CorrelationIdFilter`** : valide `X-Correlation-ID` (`^[A-Za-z0-9._:-]{1,128}$`) ou génère un UUID v4, le propage vers les services aval et le renvoie dans la réponse HTTP.
- **Journalisation JSON** : émet `{"event":"gateway_request","method":...,"path":...,"status":...,"durationMs":...,"correlationId":...}` sans jamais journaliser `Authorization`, les cookies ni les paramètres de requête.
- **OIDC A08** : `forward-headers-strategy: framework` et les filtres `X-Forwarded-*` transmettent `X-Forwarded-Proto`, `X-Forwarded-Host` et `X-Forwarded-Port` à WildFly. Pour exposer le cœur sur `http://127.0.0.1:8090/municity`, ajouter `http://127.0.0.1:8090/municity/connexion` et `http://127.0.0.1:8090/municity/` aux URI du client `municity-core` dans Keycloak (B04).

## 5. Vérification locale

```powershell
mvn -f gateway/pom.xml -B -ntp clean verify
```

