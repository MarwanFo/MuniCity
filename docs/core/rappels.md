# F-10 · Rappels JMS du guichet et des dossiers

Le minuteur EJB s'exécute toutes les minutes. Il relit les objets encore éligibles, ce qui permet de rattraper une interruption tant que le rappel reste utile. Les délais suivants sont des choix de démonstration configurables au démarrage de WildFly par des entiers positifs.

| Variable | Défaut | Règle |
| --- | --- | --- |
| `MUNICITY_RAPPEL_RDV_HEURES` | 24 | Du seuil inclus au début exclu, en heures réelles. Uniquement les rendez-vous confirmés. |
| `MUNICITY_RAPPEL_DELAI_JOURS` | 2 | Du début de J−2 à la fin du jour de l’échéance, selon Africa/Casablanca. |

Le destinataire est le citoyen titulaire, hors profil archivé. Le traitement utilise la date légale déjà enregistrée par F-07, sans la recalculer. Seules les demandes déposées avec une échéance et un statut DEPOSEE, EN_COURS, EN_INSTRUCTION ou SOUS_RESERVE sont prises en compte.

## Livraison et reprise

La migration V13 définit la vue des rappels et la clé unique de chaque objet avec sa date. Deux nœuds concurrents peuvent tenter la même insertion. PostgreSQL ne conserve qu'un événement dans la transaction JTA. Un report à une nouvelle date autorise un nouveau rappel.

Le relais A06 vérifie à nouveau la validité et le destinataire avant l'envoi. Une ligne devenue obsolète reste en base sans être diffusée. Configurer `MUNICITY_JMS_URL`, `MUNICITY_JMS_USER` et `MUNICITY_JMS_PASSWORD` pour Artemis. Sans URL les événements attendent dans la base.

Sur le topic `municity.events`, B05 doit reconnaître les deux nouveaux types du [schéma](../contracts/events-v1.schema.json) avant activation en environnement partagé.

- [AppointmentReminder](../contracts/examples/appointment-reminder.json) contient l'heure du rendez-vous et l'annexe.
- [ApplicationDeadlineReminder](../contracts/examples/application-deadline-reminder.json) indique la date limite du traitement du dossier, sans préjuger de la décision.

La livraison JMS peut être répétée en cas de panne entre envoi et validation de la transaction. B05 doit dédupliquer par eventId. La clé du rappel reste interne au cœur.

## Reproduire la démonstration

Utiliser Java 21, Maven et Docker actif. Les tests démarrent PostgreSQL 16 et un courtier Artemis embarqué.

```sh
mvn -B -ntp -Dit.test=RappelsIT verify
mvn -B -ntp clean verify
```

Dans `RappelsIT`, observer le dossier du 9 octobre 2035 à partir du 7 à minuit au Maroc et le rendez-vous du 8 octobre à 09 h UTC à partir du 7 à 09 h UTC. Relancer le minuteur sans changer la date de ces objets conserve deux événements. Consulter `target/failsafe-reports/ma.municity.service.RappelsIT.txt`.

Pour une démo isolée, utiliser une base vierge distincte. Cette branche reprend les migrations V3, V4, V5, V7 et V9 des branches du cœur. Sur la base commune, appliquer les migrations antérieures dans l'ordre avant V13. La réception par B05 et la remise dans MailHog se vérifient séparément avec le binôme.
