# Validation finale et recette côté B (B20)

Ce document complète la fiche de recette commune de A ([`docs/recette/recette-commune.md`](../recette/recette-commune.md)) pour le périmètre **Rôle B (Chaymae Bentaleb)** avant et après fusion sur `develop` / `main` et publication du tag `v1.0.0`.

> **Statut d'honnêteté :** À la date de rédaction, `develop` est encore sur le socle initial (`8ad8b76`) et les PRs de B (`B03` à `B19`) ainsi que celles de A (`A05` à `A20`) sont en attente de fusion. Les contrôles ci-dessous distinguent explicitement ce qui est **déjà validé par module/branche** et ce qui doit être **ré-exécuté sur le système intégré et les images `v1.0.0`**.

---

## 1. Inventaire des livrables B (`B01` à `B20`)

| Tâche | Branche | Objet principal | Statut module |
|---|---|---|---|
| B01 | `develop` | Vérification initiale du poste et du socle | Validé |
| B02 | `feature/infra-contrats-b02` | Contrats `identity.md`, `taxes.md`, `payments.md` + schémas Draft 2020-12 | Validé (`verify-contracts.mjs`) |
| B03 | `feature/infra-environnement-local-b03` | `docker-compose.yml`, `.env.example`, Artemis, MailHog, Postgres | Validé localement |
| B04 | `feature/infra-keycloak-b04` | Realm `municity`, 7 rôles §4, PKCE `S256`, thème FR/EN | Validé (`5/5` + `8/8` smoke) |
| B05 | `feature/F-25-notification-service-b05` | `notification-service` (WildFly 38, MDB durable, déduplication) | Validé |
| B06 | `feature/F-26-courriel-mailhog-b06` | Courriels FR/EN via MailHog + suivi par canal | Validé |
| B07 | `feature/infra-gateway-consul-b07` | API Gateway + Consul + routage `:8090` | Validé |
| B08 | `feature/infra-securite-api-b08` | JWT `RS256`/JWKS, rate limiting, headers sécurité, `X-Correlation-Id` | Validé |
| B09 | `feature/F-15-F-16-tax-service-b09` | `tax-service` (F-15, F-16), calcul et consultation | Validé |
| B10 | `feature/F-17-F-18-majorations-rm04-b10` | Majorations + règle `RM-04` (> 12 mois) | Validé |
| B11 | `feature/infra-livraison-v010-b11` | `docker-compose.prod.yml` + images GHCR (`v0.1.0` → `v1.0.0`) | Validé |
| B12 | `feature/F-23-registre-soap-b12` | Registre national SOAP + WSDL + simulation panne | Validé |
| B13 | `feature/F-23-calcul-rm03-b13` | Exonérations `RM-03` + reprise après panne SOAP | Validé |
| B14 | `feature/F-22-F-24-paiements-quittance-b14` | `payment-service`, idempotence, quittance PDF | Validé |
| B15 | `feature/F-24-remboursements-rapprochement-b15` | Remboursements plafonnés, rapprochement, DLQ | Validé |
| B16 | `feature/F-26-F-27-websocket-historique-b16` | WebSocket `/ws/notifications`, SMS simulé, widget `.mc-notifications` | Validé (`13/13`) |
| B17 | `feature/infra-observabilite-b17` | Prometheus, Grafana, métriques et corrélation JSON HTTP/JMS | Validé |
| B18 | `feature/infra-recette-demo-b18` | Jeux de démo (`infra/demo/bootstrap-demo.*`), idempotence, sans secret | Validé (`4/4`) |
| B19 | `feature/docs-rapport-transfert-b19` | Rapport `rapport-b19.md`, URLs `inventaire-urls-b19.md`, Postman | Validé (`2/2`) |
| B20 | `feature/infra-validation-finale-b20` | Checklist finale, procédure `v1.0.0` sans build local et recette Gateway | Présente fiche |

---

## 2. Relecture de la PR de A et points de synchronisation

Points vérifiés dans `docs/recette/recette-commune.md` (PR A20) :
- **Périmètre à deux (§10)** : cœur + notifications + taxes + paiements/SOAP + Gateway + CI complète (signalements et guichet virtuel exclus).
- **Preuves exigées** : `RM01Test`, `RM02Test`, `RM03Test`, `RM04Test`, `RM06Test`, `RM07Test`, `RM08Test`, couverture JaCoCo cœur >= 60 %, SonarCloud, OWASP Dependency-Check, Trivy.
- **Démonstration croisée** :
  - Marwan (A) : réservation, conflit concurrent (`RM-07` à deux navigateurs), décision.
  - Chaymae (B) : notification temps réel, exonération fiscale (`RM-03`), panne SOAP puis reprise et quittance PDF.

---

## 3. Procédure post-publication `v1.0.0` (second PC, sans build local)

À exécuter sur le second PC dès que `develop` est fusionné dans `main`, que le tag `v1.0.0` est posé et que le workflow GHCR a publié les images :

1. Préparer la configuration sans aucun secret versionné :
   ```powershell
   Copy-Item .env.example .env
   ```
   Renseigner `IMAGE_TAG=v1.0.0` (ou la variable d'étiquette définie dans `docker-compose.prod.yml`) et les mots de passe de démonstration.
2. Télécharger uniquement les images publiées (aucun `build` local) et démarrer :
   ```powershell
   docker compose -f docker-compose.prod.yml --env-file .env pull
   docker compose -f docker-compose.prod.yml --env-file .env up -d --wait
   docker compose -f docker-compose.prod.yml ps
   ```
3. Charger le jeu de démonstration idempotent (sans doublons au second lancement) :
   ```powershell
   ./infra/demo/bootstrap-demo.ps1
   ```

---

## 4. Parcours complet via la Gateway (`http://localhost:8090`)

- [ ] **Authentification Keycloak** : connexion OIDC PKCE `S256` (`/realms/municity`) avec `citoyen.demo`, `instructeur.demo` et `regisseur.demo`.
- [ ] **Fiscalité & RM-04** : `GET /api/v1/taxes`, `GET /api/v1/taxes/eligibility`, blocage si impayé > 12 mois.
- [ ] **Exonération & panne SOAP (RM-03)** : `POST /api/v1/taxes/exemptions` pendant coupure `registre-national-soap`, passage en `EN_ATTENTE_REGISTRE_NATIONAL`, reprise automatique après redémarrage SOAP.
- [ ] **Paiement & quittance PDF** : `POST /api/v1/payments` avec `Idempotency-Key` (rejeu sans double débit), téléchargement de la quittance PDF numérotée, contrôle remboursement (`<=` montant payé) et rapprochement journalier.
- [ ] **Notifications temps réel & courriel** : réception sur `/ws/notifications` isolée au destinataire, historique paginé `/api/v1/notifications`, courriel visible dans MailHog (`:8025`).
- [ ] **Observabilité** : métriques disponibles dans Prometheus (`:9090`), tableaux de bord Grafana (`:3000`) et traçage `X-Correlation-Id` dans les logs HTTP et JMS.
- [ ] **Qualité & sécurité finales** : `mvn clean verify`, scans OWASP/Trivy sur les images `v1.0.0`, vidéo <= 5 min ajoutée au `README.md`, rapport PDF 15-25 pages assemblé.
