# Environnement local · Infrastructure B03

Ce document fournit au cœur Jakarta EE (rôle A) la configuration JMS, les réseaux Docker et la liste des images de l’environnement local défini dans [docker-compose.yml](../../docker-compose.yml).

## 1. Liste des images (B03)

| Service Compose | Image | Réseaux | Ports exposés (localhost) | Volume persistant |
|---|---|---|---|---|
| `postgres-core` | `postgres:16-alpine` | `data` | Aucun (interne uniquement) | `postgres_core_data` |
| `artemis` | `apache/activemq-artemis:2.37.0-alpine` | `backend`, `data` | `61616` (JMS), `8161` (console) | `artemis_data` |
| `mailhog` | `mailhog/mailhog:v1.0.1` | `frontend`, `backend` | `1025` (SMTP), `8025` (Web UI) | — |

## 2. Configuration JMS (Apache ActiveMQ Artemis)

- **URL du broker (réseau Docker `backend` / `data`)** : `tcp://artemis:61616`
- **URL locale (hors conteneur)** : `tcp://127.0.0.1:61616`
- **Authentification** : `ARTEMIS_USER` / `ARTEMIS_PASSWORD` (définis dans `.env`, jamais versionnés ; `ANONYMOUS_LOGIN=false`).
- **Destinations déclarées** ([broker.xml](../../infra/artemis/etc-override/broker.xml)) :
  - `municity.events` : topic multicast persistant pour les événements métier (supporte les abonnements durables).
  - `municity.notifications` : queue anycast de traitement des notifications.
  - `DLQ` : file d’erreurs (*Dead Letter Queue*), alimentée après `3` tentatives de livraison (`redelivery-delay = 2000 ms`).

## 3. Variables PostgreSQL pour le cœur (A03)

```env
MUNICITY_DB_URL=jdbc:postgresql://postgres-core:5432/municity
MUNICITY_DB_USER=municity
MUNICITY_DB_PASSWORD=<mot-de-passe-.env>
```

## 4. Démarrage et vérification locale

```powershell
Copy-Item .env.example .env
# Remplacer les valeurs CHANGE_ME_* dans .env
docker compose config
docker compose up -d
docker compose ps
```

