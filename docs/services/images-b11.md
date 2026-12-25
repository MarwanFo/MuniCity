# Inventaire des images et livraison · B11 (v0.1.0, D-07 / D-08 / D-09)

Ce document recense les chemins de build, les sondes et les images GHCR versionnées utilisées par [docker-compose.prod.yml](../../docker-compose.prod.yml) pour la livraison **v0.1.0** (sans compilation locale).

## 1. Inventaire des images applicatives (pour A12 CI/CD & Trivy)

| Composant | Contexte de build | Dockerfile | Utilisateur | Sonde de santé | Image GHCR (`MUNICITY_VERSION=0.1.0`) |
|---|---|---|---|---|---|
| Cœur Jakarta EE (A) | `.` | `Dockerfile` | `1000:1000` | `http://127.0.0.1:9990/health/ready` (`municity-db`) | `ghcr.io/marwanfo/municity-core:0.1.0` |
| API Gateway (B) | `gateway` | `gateway/Dockerfile` | `1000:1000` | `http://127.0.0.1:8090/actuator/health` | `ghcr.io/marwanfo/municity-gateway:0.1.0` |
| Notifications (B) | `services/notification-service` | `services/notification-service/Dockerfile` | `1000:1000` | `http://127.0.0.1:9990/health/ready` (`notification-db`) | `ghcr.io/marwanfo/municity-notification-service:0.1.0` |
| Taxes locales (B) | `services/tax-service` | `services/tax-service/Dockerfile` | `1000:1000` | `http://127.0.0.1:8091/actuator/health` | `ghcr.io/marwanfo/municity-tax-service:0.1.0` |

Tous les Dockerfiles utilisent une construction **multi-stage** (Maven JDK 21 → JRE 21 léger) et s’exécutent avec un utilisateur **non-root (`1000:1000`)**.

## 2. Démarrage depuis v0.1.0 sans compilation locale

```powershell
# Vérifier la syntaxe (aucune directive build: présente)
docker compose --env-file .env -f docker-compose.prod.yml config --quiet

# Démarrer depuis les images publiées sur GHCR
$env:MUNICITY_VERSION="0.1.0"
docker compose --env-file .env -f docker-compose.prod.yml up -d
```

