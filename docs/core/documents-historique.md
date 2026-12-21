# A16 · Documents et historique (#37, #38)

## Délivrance

Le guichet ouvre `/municity/delivrance`. La requête limite les résultats aux décisions ACCORD des demandes ACCORDEE de l’annexe de l’agent actif. Le bouton déclenche un POST avec jeton CSRF et redirige vers le téléchargement. Le verrou sur le dossier et la décision, puis la relecture du document, évitent une deuxième émission. Une contrainte unique sur decision_id complète la protection. La séquence produit un numéro MC-année-séquence, avec des trous possibles après annulation.

Définir sur le serveur avant démarrage les deux variables suivantes.

| Variable | Utilisation |
| --- | --- |
| MUNICITY_PIECES_DIR | Dossier absolu privé, persistant et accessible en écriture, hors déploiement et racine web. Même stockage que F-04. |
| MUNICITY_PUBLIC_URL | Base publique HTTPS du cœur avec contexte, par exemple `https://commune.example/municity`. Pour les tests locaux uniquement, `http://localhost:8080/municity` convient. |

Le PDF est conservé hors base sous un UUID indépendant. Le code QR mène à `/verifier?code=...` avec un autre UUID aléatoire. La vérification publique renvoie le numéro et la date ou HTTP 404. Elle confirme l’enregistrement de cette référence. Un QR recopié sur une autre feuille ne garantit pas l’intégrité de son contenu. Le téléchargement nécessite l’identité du propriétaire ou un agent actif du guichet de l’annexe. Les actions sont tracées dans journal_audit sans stocker la clé QR dans le journal.

Le libellé de la démarche est celui de la révision du dossier. Le gabarit commun en français porte le titulaire, l’annexe, la référence du dossier et le signataire de la décision. Des modèles particuliers et les textes réglementaires propres aux démarches restent à valider avec la commune. La police intégrée est Liberation Sans. Une valeur que la police ne peut pas imprimer bloque la génération.

## Historique et interface proposée à B14

`GET /municity/historique` résout le propriétaire par son principal authentifié. L’ordre décroissant utilise la date de dépôt, la réservation (avec la date du créneau en détail), la signature, l’émission et le paiement. Un paiement sans date utilise l’heure de réception du statut. L’écran ne lance aucun encaissement. Les signalements sont exclus du périmètre binôme du plan. Le conteneur HTML `notifications-citoyen` est réservé au composant B16.

B02 documente la réponse unitaire d’un paiement et ne fournit pas de liste par citoyen. Les deux routes suivantes sont proposées côté cœur, sans modification de payment-service. Elles nécessitent une identité technique authentifiée et le rôle dédié PAYMENT_SERVICE. Configurer le client technique et la validation du jeton avec A08 avant exposition. Ne jamais attribuer ce rôle à une session citoyenne.

- `GET /municity/api/v1/montants/{numeroDossier}` retourne referenceId, citizenId (UUID métier), amount (frais de base figés au dépôt) et currency MAD. B14 vérifie le propriétaire, calcule les exonérations et reste seul responsable du solde et de l’idempotence du débit.
- `PUT /municity/api/v1/suivi-paiements/{paymentId}` reçoit le JSON de réponse B02 avec Content-Type application/json. Longueur maximale 8 Kio. Retour 204 après ajout, mise à jour ou répétition. Un identifiant attribué à un autre propriétaire ou une régression depuis PAID vers PENDING donne 409. Le numéro de quittance apparaît pour PAID. Le PDF de quittance reste chez B14. Raccorder son lien authentifié lorsque le contrat de téléchargement sera disponible.
- Tant que B14 n’envoie pas ses données, aucune ligne de paiement fictive ne figure dans l’historique. Confirmer le transport de mise à jour, les références des taxes et les droits techniques avec Chaymae. Tester ensuite les statuts, la quittance et l’actualisation avec son service réel.

## Démo reproductible

Exécuter `mvn -B -ntp clean verify` avec Java 21 et Docker. ParcoursIT décode le QR dans le rendu du PDF, vérifie le propriétaire, la concurrence, l’ordre et les mises à jour de paiement.

Pour une démo sur une base jetable migrée, charger une seule fois les fixtures sous `src/test/resources`, d’abord `fixtures/R__guichet.sql` puis `instruction/R__instruction.sql`. Utiliser les sujets guichet (AGENT_GUICHET), test-a et test-b (CITOYEN). Simuler un accord de F-13 uniquement dans cette base de test.

```sql
UPDATE demande SET statut='ACCORDEE', frais_mad=120 WHERE numero='MC-1';
INSERT INTO decision(id,demande_id,signataire_id,nature,signee_le)
SELECT gen_random_uuid(),d.id,a.id,'ACCORD',now()
FROM demande d CROSS JOIN agent a WHERE d.numero='MC-1' AND a.sub_keycloak='sara';
```

1. Délivrer le document au guichet, scanner le code et comparer le numéro et la date. Un code inconnu donne 404.
2. Télécharger le même PDF depuis l’historique de test-a. La même URL sous test-b donne 403.
3. Avec le client technique, lire le montant de MC-1 et transmettre un paiement B02 de test pour ce propriétaire. Vérifier le statut en attente, puis PAID et le numéro de quittance. Actualiser plusieurs fois et vérifier qu’une seule ligne existe.
4. Les migrations V5, V7, V9, V15 et V16 ainsi que le stockage, la corrélation et le portail sont repris des branches du cœur pour la vérification isolée. Tester l’ensemble sur une base neuve lors de la fusion.
