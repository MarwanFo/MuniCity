# F-06 · Publication de la réservation

Le cœur produit le [contrat AppointmentBooked v1](../contracts/appointments.md). Le service de notification reçoit les messages par son propre abonnement durable. La réservation ne dépend pas de la disponibilité du serveur de messagerie.

## Activer la publication sur WildFly

1. Préparer le topic Artemis `municity.events` (MULTICAST), la persistance du broker et les droits de production du compte du cœur. Créer **avant le premier envoi** l'abonnement durable du service de notifications. Un topic ne conserve pas de messages pour un futur abonné qui ne s'est jamais inscrit.
2. Fournir au processus WildFly les variables suivantes. Le module client Artemis est fourni par WildFly 38, sans serveur JMS supplémentaire dans le WAR.
3. Démarrer le cœur. Flyway applique V3 avant le démarrage du relais. Sans URL, les réservations enregistrent toujours les événements. Le relais les reprendra au prochain démarrage avec une URL configurée.

| Variable | Valeur |
| --- | --- |
| `MUNICITY_JMS_URL` | URL du connecteur CORE Artemis accessible depuis WildFly, par exemple `tcp://artemis:61616` sur un réseau local de test. |
| `MUNICITY_JMS_USER` | Compte de production du cœur. |
| `MUNICITY_JMS_PASSWORD` | Secret du compte, fourni en dehors du dépôt. |

## De la réservation au topic

- `ReservationService.reserver` écrit le rendez-vous et son événement dans la même transaction JTA. L'adresse provient du profil du citoyen. Le filtre HTTP propage `X-Correlation-ID` (1 à 128 lettres ASCII, chiffres ou caractères `._:-`) ou génère un UUID. Le JSON et `JMSCorrelationID` transportent le même identifiant.
- Chaque seconde, `RelaisEvenements` verrouille au plus une ligne éligible. PostgreSQL ignore les lignes déjà verrouillées par un autre relais. `PublicationJms` envoie un `TextMessage` persistant hors transaction JTA et attend la confirmation du broker avant le marquage en base.
- En cas d'échec JMS, le relais attend 5, 10, 20, 40, 80, 160 puis 300 secondes entre les tentatives. L'événement reste en base jusqu'à la reprise. Si l'envoi réussit et que le marquage échoue, le même JSON peut être livré deux fois. B05 doit dédupliquer par `eventId`.
- `publie_le` prouve l'envoi au broker. La réception du courriel se vérifie séparément dans MailHog avec B05 et B06. Pour diagnostiquer un retard, consulter les métadonnées sans afficher le contenu ni l'adresse du destinataire.

```sql
SELECT id, type, cree_le, tentatives, prochaine_tentative,
       contenu_json ->> 'correlationId' AS correlation_id
FROM evenement_sortant
WHERE publie_le IS NULL
ORDER BY prochaine_tentative, cree_le, id;
```

## Démonstration isolée

Avec Java 21, Maven et Docker démarré, lancer depuis la racine du dépôt

```powershell
mvn -B -ntp clean verify "-Dit.test=RM07Test"
```

Le test utilise PostgreSQL 16 dans un conteneur temporaire et Artemis embarqué. Il ne requiert ni identifiants réels ni MailHog. Dans la sortie, comparer les lignes `a_reessayer` et `envoyee`. Elles portent le même `eventId`. Le test avance l'échéance en base pour éviter une attente réelle. Il vérifie le contenu reçu après reconnexion, le mode persistant et l'absence de deuxième envoi après marquage.

Pour la démonstration commune, démarrer B05 et B06 avec MailHog avant d'activer le relais. Depuis le formulaire A05 avec une identité B04, réserver une place, retrouver l'identifiant de corrélation de la réponse HTTP dans les journaux du cœur, puis vérifier un seul courriel dans MailHog. Rejouer le même événement sur une plateforme de test pour vérifier la déduplication côté B05. Répéter sur les deux postes avec des profils fictifs.
