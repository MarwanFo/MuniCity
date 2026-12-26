# Microservice Taxes locales · B09 (F-15, F-16)

Service Spring Boot 3 autonome sous `services/tax-service/`, avec sa propre base PostgreSQL 16 (`municity_taxes`), migrations Flyway, API REST `/api/v1/taxes/**` + `/api/v1/taxpayers/{citizenId}/eligibility`, documentation OpenAPI et interface web conforme à [DESIGN_SYSTEM.md](../../DESIGN_SYSTEM.md).

## 1. Fonctionnalités (F-15, F-16)

- **Assiettes fiscales (`tax_asset`)** : biens imposables (`PROPERTY`), activités commerciales (`COMMERCIAL_ACTIVITY`), enseignes (`SIGNAGE`).
- **Émission annuelle unique (`tax_notice`)** : contrainte unique `(asset_id, fiscal_year)` en base et contrôle applicatif idempotent. Deux émissions pour la même assiette et la même année ne créent qu’un seul avis.
- **Isolation par foyer** : un `CITOYEN` ne peut consulter que ses propres avis et assiettes (`403 FORBIDDEN` sur tout autre foyer).
- La spécification OpenAPI est disponible à `/api/v1/taxes/openapi`. La page de consultation locale conserve l'adresse `/api/v1/taxes/swagger-ui.html`. Pour exécuter les requêtes, importer la spécification dans Postman avec le jeton du rôle testé.
- **Interface web (via Gateway)** : `/api/v1/taxes/ui/` (palette `.mc`, polices, breakpoints `760px` / `430px`, FR/EN, `annexe.svg`, états vides/erreurs accessibles).

## 2. Vérification locale

```powershell
mvn -f services/tax-service/pom.xml -B -ntp clean verify
```

