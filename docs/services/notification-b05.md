# Service de notifications · B05 (F-25)

Microservice Jakarta EE 10 / WildFly 38 autonome sous `services/notification-service/`, possédant son propre `pom.xml`, sa propre base PostgreSQL 16 (`municity_notifications`) et son image Docker multi-stage non-root (`USER 1000:1000`).

## 1. Architecture de consommation (F-25)

1. **`EventsTopicMdb`** s’abonne en **abonnement durable** (`notification-service-events`) au topic Artemis `municity.events` (`java:/jms/topic/municity.events`).
2. **`EventParser`** valide strictement le JSON selon le contrat fermé `events-v1.schema.json` (version `1`, formats UUID/RFC 3339/email, enums autorisés, rejet de tout champ inconnu comme `cin`).
3. **`NotificationIngestionService`** :
   - vérifie `event_id` (clé primaire unique dans `received_event`) : un rejeu est retourné `DUPLICATE` et acquitté sans doublon ;
   - gère l’arrivée désordonnée : si `AppointmentCancelled` a déjà été reçu pour `appointmentId`, un `AppointmentBooked` tardif est enregistré `IGNORED_LATE_BOOKING` sans envoi ;
   - persiste `notification_job` (`UNIQUE(event_id)`) puis enfile un message persistant dans la queue durable `municity.notifications` (`java:/jms/queue/municity.notifications`).
4. **Messages illisibles / invalides / erreurs temporaires** : `context.setRollbackOnly()` journalise uniquement `correlationId` et le motif (aucun corps JSON ni email) puis laisse Artemis effectuer **3 tentatives bornées** (`broker.xml`) avant envoi vers `DLQ`.

## 2. Variables d’environnement

| Variable | Rôle |
|---|---|
| `NOTIFICATION_DB_URL` | `jdbc:postgresql://postgres-notifications:5432/municity_notifications` |
| `NOTIFICATION_DB_USER` | Utilisateur DB propriétaire du service |
| `NOTIFICATION_DB_PASSWORD` | Mot de passe DB (injecté par `.env`) |
| `ARTEMIS_HOST` / `ARTEMIS_PORT` | Broker Artemis (`artemis` / `61616`) |
| `ARTEMIS_USER` / `ARTEMIS_PASSWORD` | Compte broker JMS (injecté par `.env`) |

## 3. Vérification locale

```powershell
mvn -f services/notification-service/pom.xml -B -ntp clean verify
```

> **Limite actuelle (avant B06)** : le test d’intégration bout-en-bout Artemis + PostgreSQL + envoi SMTP MailHog sera vérifié avec le worker d’envoi courriel (B06) et le jalon commun A06.

