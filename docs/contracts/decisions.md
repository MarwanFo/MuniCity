# Décisions · Contrat JMS v1

Après signature, le cœur publie [DecisionIssued](examples/decision-issued.json) sur `municity.events`. Utiliser [l’enveloppe et les règles de livraison communes](appointments.md) et le [schéma JSON](events-v1.schema.json). Le destinataire est le citoyen propriétaire de la demande.

| Champ supplémentaire obligatoire | Sens |
| --- | --- |
| applicationId | Identifiant opaque de la demande. |
| decisionId | Identifiant unique de la décision signée. Une nouvelle décision sur le même dossier possède son propre identifiant. |
| outcome | APPROVED pour un accord, REJECTED pour un refus motivé, MORE_INFORMATION_REQUIRED pour un complément. |

Le responsable du service ou son délégataire actif signe. L’instructeur qui propose une décision ne peut signer que sous délégation valide. En cas de délégation expirée, refuser avec 403 et tracer le refus. Pour une autorisation commerciale, contrôler l’éligibilité fiscale avant l’accord.

Le motif du refus est obligatoire dans le dossier. Le citoyen le consulte après authentification. La notification indique le résultat et invite à consulter le dossier. Un accord ne garantit pas encore la disponibilité du PDF. Les pièces, le motif détaillé et le QR restent dans le cœur.

**Vérifications proposées à B02**

- Lire le JSON fourni avec un parseur indépendant. Attendre `applicationId = dem-54` et `outcome = APPROVED`.
- Remplacer le résultat par `PENDING` ou ajouter un champ `cin`. Le schéma doit refuser le message. Appliquer le traitement DLQ commun.
- Rejouer le même eventId après reprise. Une seule notification doit être planifiée. Après un complément, une décision finale sur la même demande reçoit un nouveau decisionId et un nouvel eventId.
