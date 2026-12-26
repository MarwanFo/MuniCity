# Rapport technique et transfert · Bloc B (Chaymae Bentaleb) · B19

Contribution de **Chaymae Bentaleb (Rôle B)** pour le rapport technique MuniCity : architecture des microservices, sécurité distribuée, séquence **RM-03**, déploiement, incidents rencontrés et bilan individuel.

## 1. Séquence RM-03 · Calcul d’exonération et panne SOAP

```mermaid
sequenceDiagram
    autonumber
    actor Citoyen as Citoyen / Régisseur
    participant GW as API Gateway (:8090)
    participant PAY as payment-service (:8092)
    participant DB as PostgreSQL Payments
    participant SOAP as registry-simulator (:8095)

    Citoyen->>GW: POST /api/v1/payments/exemptions/calculate (Bearer JWT)
    GW->>GW: Valide RS256, exp, aud=municity-api, quota 100 req/min
    GW->>PAY: Forward + X-Auth-Sub, X-Auth-Roles, X-Correlation-ID
    PAY->>SOAP: SOAP getHouseholdSituation(householdId) (timeout 2s)
    alt Registre national disponible
        SOAP-->>PAY: HouseholdSituation (ex. SOCIAL_AID, eligible=true)
        PAY->>DB: SELECT ... FOR UPDATE (household_exemption_quota)
        DB-->>PAY: Plafond annuel restant (ex. 1000.00 MAD)
        PAY->>DB: Enregistre CALCULATED + quota mis à jour
        PAY-->>GW: 200 OK (netAmountMad)
    else Timeout ou panne SOAP (Circuit Breaker ouvert)
        SOAP--xPAY: SocketTimeoutException / Connection refused
        PAY->>DB: Enregistre EN_ATTENTE_REGISTRE_NATIONAL (sans consommer le plafond)
        PAY-->>GW: 202 Accepted (EN_ATTENTE_REGISTRE_NATIONAL)
        Note over PAY,SOAP: Recalcul planifié (@Scheduled) dès retour du service SOAP
    end
```

## 2. Diagramme de déploiement (4 couches)

```mermaid
flowchart TB
    Client["Navigateur / Client API"] -->|"HTTP/HTTPS :8090"| GW["municity-gateway\nSpring Cloud Gateway"]
    subgraph Backend["Réseau backend (interne)"]
        GW --> CORE["municity-core\nWildFly 38 / Jakarta EE"]
        GW --> TAX["tax-service :8091\nSpring Boot 3"]
        GW --> PAY["payment-service :8092\nSpring Boot 3 + JAX-WS"]
        GW --> NOTIF["notification-service\nWildFly 38 / MDB + WS"]
        PAY -->|"SOAP :8095"| SOAP["registry-simulator\nJAX-WS"]
        CORE -->|"JMS Topic"| ART["ActiveMQ Artemis :61616"]
        ART -->|"Durable Sub + Queue"| NOTIF
        NOTIF -->|"SMTP :1025"| MAIL["MailHog"]
        GW --- CONSUL["Consul :8500"]
        GW --- KC["Keycloak :8180"]
        PROM["Prometheus :9090"] --> GRAF["Grafana :3000"]
    end
    subgraph Data["Réseau data (isolé)"]
        CORE --> PG1[("postgres-core")]
        NOTIF --> PG2[("postgres-notifications")]
        TAX --> PG3[("postgres-taxes")]
        PAY --> PG4[("postgres-payments")]
    end
```

## 3. Choix des services et sécurité distribuée

- **Découpage par domaine** : `tax-service` (F-15 à F-18, RM-04), `payment-service` (F-22 à F-24, RM-03), `notification-service` (F-25 à F-27), `registry-simulator` (SOAP JAX-WS isolé) et `gateway` (Spring Cloud Gateway + Consul). Chaque service possède sa propre base PostgreSQL 16 et ses migrations Flyway.
- **Sécurité distribuée (S-01 à S-08, S-13/14)** :
  - Authentification centralisée Keycloak (`municity`, 7 rôles §4, mots de passe ≥ 12 car., verrouillage après 5 échecs).
  - Validation RS256 + `exp` + `aud=municity-api` à la Gateway, suppression des en-têtes `X-Auth-*` forgés, RBAC et propriété (`citizenId`), limitation à `100 req/min/utilisateur`, et appels S2S `client_credentials` (`SERVICE_INTERNE`).
  - Idempotence des paiements (`Idempotency-Key` unique en base + hash du corps) et contrôle serveur du montant dû.

## 4. Incidents rencontrés et résolutions

1. **Permissions volume Artemis non-root (`1001:1001`)** : résolu par un conteneur d'initialisation `artemis-init` exécutant `chown -R 1001:1001 /data` avant le démarrage du broker.
2. **Keycloak 24 Declarative User Profile** : l'attribut métier `citizenId` était ignoré tant qu'il n'était pas déclaré dans `declarative-user-profile` ; corrigé avec `permissions.edit = ["admin"]` pour empêcher toute usurpation par l'usager.
3. **Concurrence au premier accès sur le plafond RM-03** : l'insertion simultanée d'une nouvelle ligne `(household_id, fiscal_year)` déclenchait un rollback de la transaction externe ; corrigé par `QuotaInitializer` en `REQUIRES_NEW` suivi d'un verrou `PESSIMISTIC_WRITE`.
4. **En-têtes WebFlux en lecture seule (`ReadOnlyHttpHeaders`)** : la suppression d'en-têtes forgés via `.mutate()` échouait dans Spring Cloud Gateway ; corrigé par `ServerHttpRequestDecorator`.

## 5. Bilan individuel · Chaymae Bentaleb (Rôle B)

Ce projet distribué m'a permis de maîtriser l'intégration concrète entre un cœur Jakarta EE 10 (WildFly, EJB, MDB, WebSocket) et un écosystème Spring Boot 3 / Spring Cloud (Gateway, Consul, Resilience4j, OpenAPI, OpenPDF), tout en appliquant les exigences de sécurité OIDC/JWT, d'idempotence transactionnelle et de livraison reproductible par Docker Compose et GHCR. L'utilisation d'outils d'assistance IA (pour la génération de gabarits et de tests ciblés) a été systématiquement vérifiée par des tests automatisés (`JUnit 5`, `MockMvc`, `Ajv 2020`, tests de concurrence) et des validations sur conteneurs réels.
