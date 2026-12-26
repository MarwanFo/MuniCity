# Envoi courriel MailHog et reprise · B06 (F-26)

Ce module complète `services/notification-service` (B05) avec le traitement asynchrone de la queue `municity.notifications`, l’envoi SMTP vers MailHog et le suivi persistant des tentatives et erreurs par canal.

## 1. Composants ajoutés

- **`V2__delivery_attempts.sql`** : table `delivery_attempt` (`job_id`, `channel`, `attempt_number`, `status` ∈ `SENT`/`RETRY`/`FAILED`, `error_code`, `error_message`, `attempted_at`) pour tracer chaque tentative par canal (`EMAIL`, `SMS`, `WEBSOCKET`).
- **`EmailComposer`** : génère le sujet et le corps texte UTF-8 en français simple (*vouvoiement*), avec l’annexe et la date/heure locale convertie au fuseau **`Africa/Casablanca`** (format 24 h). Aucun HTML brut ni donnée superflue (`cin`).
- **`SmtpEmailSender`** : client SMTP UTF-8 minimal (RFC 5321) avec timeout borné (`SMTP_TIMEOUT_MS`), encodage Base64 du sujet, protection contre l’injection CRLF et échappement *dot-stuffing*.
- **`NotificationAttemptRecorder`** (`REQUIRES_NEW`) : enregistre chaque succès/échec dans une transaction indépendante afin que la trace d’échec persiste même si la transaction JMS est annulée pour déclencher la reprise Artemis.
- **`NotificationDispatchService`** : ignore de façon idempotente tout travail déjà `SENT`, sinon envoie et trace le résultat.
- **`NotificationQueueMdb`** : consomme `java:/jms/queue/municity.notifications` ; en cas d’échec SMTP, appelle `context.setRollbackOnly()` pour reprise bornée par Artemis (3 tentatives avant `DLQ`).

## 2. Intégration du cœur A03/A06 dans Compose

L’overlay [docker-compose.integration.yml](../../infra/compose/docker-compose.integration.yml) démarre dans l’ordre :
1. `postgres-core`, `postgres-notifications`, `artemis`, `mailhog` (`healthy`)
2. `notification-service` (crée l’abonnement durable **avant** l’activation du relais A06)
3. `core` (WAR A03/A06 avec `MUNICITY_JMS_URL=tcp://artemis:61616`, `MUNICITY_JMS_USER`, `MUNICITY_JMS_PASSWORD`)

## 3. Reproduire le test de panne et reprise SMTP

```powershell
# 1. Couper MailHog
docker compose stop mailhog

# 2. Réserver un créneau depuis le portail (ou publier AppointmentBooked)
#    Vérifier la trace d'échec (status = RETRY) :
docker exec municity-postgres-notifications psql -U municity_notif -d municity_notifications \
  -c "SELECT channel, attempt_number, status, error_code FROM delivery_attempt ORDER BY attempted_at DESC;"

# 3. Relancer MailHog et observer la reprise (SENT, un seul courriel dans http://127.0.0.1:8025/)
docker compose start mailhog
```

## 4. Tests unitaires et SMTP loopback

```powershell
mvn -f services/notification-service/pom.xml -B -ntp clean verify
```
