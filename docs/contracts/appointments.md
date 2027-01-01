# Rendez-vous · Contrat JMS v1

Le cœur publie un `TextMessage` JSON UTF-8 persistant sur le topic Artemis `municity.events`. Le service de notifications de Chaymae lit le texte avec son propre parseur JSON via un abonnement durable. Le [schéma v1](events-v1.schema.json) couvre aussi les [décisions](decisions.md). Activer la validation des formats UUID, date-heure et courriel.

## Enveloppe commune

| Champ obligatoire | Interprétation |
| --- | --- |
| version, type | Entier 1 et nom exact de l’événement. Distinguer les autres familles du topic avant validation. |
| eventId | UUID unique d’un fait métier, conservé à chaque nouvelle tentative. |
| occurredAt | Instant du fait métier au format RFC 3339 avec décalage ou Z. |
| correlationId | Valeur de X-Correlation-ID propagée ou générée par le traitement planifié. |
| citizenId | Identifiant métier opaque du destinataire, distinct du sujet Keycloak. |
| recipientEmail | Adresse issue du profil vérifié. Éviter de journaliser le corps du message. |

Le schéma est fermé pour limiter les données personnelles diffusées. Publier une nouvelle version pour toute modification de structure et convenir de la transition avec le consommateur.

## Événements et droits

| JSON de test | Déclencheur | Champs ajoutés à l’enveloppe |
| --- | --- | --- |
| [AppointmentBooked](examples/appointment-booked.json) | Réservation acceptée pour le citoyen connecté ou saisie par un agent de guichet autorisé dans son annexe. | appointmentId, annexId et startsAt avec décalage. |
| AppointmentOffered | Offre temporaire au premier citoyen éligible de la file de l’annexe. | appointmentId, annexId, startsAt et expiresAt. Confirmer avant expiresAt, en conservant le même appointmentId. |
| [AppointmentCancelled](examples/appointment-cancelled.json) | Annulation d’une réservation active. | Mêmes champs et reasonCode obligatoire. |

Le code `UNCONFIRMED` correspond au timer H−48, `CITIZEN_REQUEST` au titulaire et `ANNEX_CLOSURE` à une fermeture décidée par le responsable habilité. Ces codes sont proposés pour B02. Dans les exemples, le rendez-vous du 8 octobre à 09:00 +01:00 est libéré le 6 octobre à 08:00 UTC. Une offre en liste d’attente ne déclenche la réservation qu’après acceptation.

## Livraison et erreurs communes

1. Le cœur contrôle les droits et la capacité avant d’écrire le rendez-vous et l’événement sortant dans la même transaction. Si la place est prise, répondre 409. Un rollback annule les deux écritures.
2. Après commit, publier puis marquer la ligne comme envoyée. Une panne entre les deux peut provoquer une nouvelle livraison avec le même eventId. Restreindre la production de ces types au compte technique du cœur et la lecture à l’abonnement autorisé.
3. Le consommateur valide les champs puis enregistre eventId sous contrainte unique avec le travail de notification dans une transaction locale. Acquitter après commit. Un rejeu déjà traité est acquitté sans recréer le travail. Une annulation possède un nouvel eventId. Si elle arrive avant la réservation, ignorer la réservation tardive pour cet appointmentId.
4. Exemple invalide : supprimer `reasonCode` de l’annulation. Isoler le message en file d’erreur (DLQ), sans envoi au citoyen. En cas de panne temporaire, réessayer un nombre borné de fois avant DLQ. Conserver eventId lors de la reprise.

## Vérification indépendante du cœur

Depuis la racine, avec PowerShell 7.4 ou plus récent, lire les exemples et vérifier le schéma. Un exemple valide produit une ligne avec son type et son identifiant.

```powershell
$schema = './docs/contracts/events-v1.schema.json'
Get-ChildItem ./docs/contracts/examples/*.json | ForEach-Object {
    $json = Get-Content -Raw -LiteralPath $_.FullName
    if (!(Test-Json -Json $json -SchemaFile $schema)) { throw $_.Name }
    $json | ConvertFrom-Json | Select-Object type, eventId, citizenId
}
```

Pour le test d’intégration B05, envoyer deux fois la réservation puis une fois l’annulation. Attendre deux notifications distinctes pour le même rendez-vous. Le test de schéma porte sur le format. La livraison Artemis et la déduplication seront vérifiées avec A06 et B05.
