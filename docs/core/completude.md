# F-08 · Contrôle de complétude (RM-02)

Le parcours F-07 contrôle les fichiers avant le dépôt. La page `/municity/completude` contrôle un dossier **déjà enregistré**. Une pièce peut avoir expiré depuis le dépôt. Un brouillon F-07 reste en session et ne peut pas être soumis au responsable depuis cette page.

## Règle et point d'intégration

- Le service charge les exigences de la révision associée à la demande. Les types de pièces des tests sont fictifs. Les exigences officielles se configurent dans le catalogue.
- Pour un type donné, la dernière pièce déposée remplace les précédentes. Une pièce facultative absente est admise. Toute pièce fournie et périmée bloque le dossier. Une pièce sans échéance ou valable jusqu'à aujourd'hui reste recevable, selon la date `Africa/Casablanca`.
- La contrainte Jakarta Bean Validation `@DossierComplet` applique la règle au relevé calculé côté serveur. Au moment de passer en instruction, le service appelant doit utiliser `CompletudeService.exigerCompletude(numero)` dans sa transaction. Le refus 409 provoque un rollback. Le futur module d'instruction et l'affectation automatique restent à intégrer.
- Le responsable actif désigné sur le dossier doit appartenir à la même annexe et au même service. Il peut accepter un dossier bloqué sous réserve avec une justification de 1 à 1 000 caractères et un seul instructeur actif affecté. L'instructeur peut consulter son dossier et son alerte. Les profils ADMIN et REGISSEUR sont exclus, y compris en cas de cumul.
- Le service verrouille la demande, relit les exigences et vérifie la version. Le statut `SOUS_RESERVE` autorise l'instruction sans préjuger de la décision finale. La dérogation unique, sa justification et l'alerte en attente sont enregistrées dans la transaction JTA. Une double soumission renvoie 409.

## Messagerie interne

Sur Artemis, prévoir une file durable ANYCAST `municity.completude` avec des droits d'envoi et de consommation limités au cœur, une politique de redistribution et une DLQ. Configurer `MUNICITY_JMS_URL`, `MUNICITY_JMS_USER` et `MUNICITY_JMS_PASSWORD` hors du dépôt. Le contrat public de notification des citoyens reste inchangé.

Le relais émet un TextMessage persistant de type `DossierSousReserve`. Le corps contient l'UUID de la dérogation. La propriété `instructeurId` désigne l'agent destinataire et le JMSCorrelationID reprend la corrélation HTTP. La justification et les pièces restent dans le cœur.

Sans URL, la ligne reste en attente. Après une panne, le délai entre tentatives augmente de 5 secondes à 5 minutes. L'envoi peut être rejoué si le marquage en base échoue. Le consommateur vérifie le couple événement et destinataire puis conserve la première date de réception avant d'acquitter le message. L'instructeur voit l'alerte au chargement de la page si le dossier lui est toujours affecté.

## Vérification

Avec JDK 21, Maven et Docker démarré, depuis la racine du dépôt, exécuter

```powershell
mvn -B -ntp clean verify "-Dit.test=RM02Test"
mvn -B -ntp clean verify
```

Les tests utilisent PostgreSQL 16 via Testcontainers et un broker Artemis embarqué. Les migrations V5, V7 et V8 et les composants de corrélation sont repris à l'identique des branches en attente. Pour tester l'ensemble, réunir les changements A05 à F-07 avec F-08 sur une base **de test neuve** afin d'appliquer toutes les migrations dans l'ordre. Activer le profil Maven `-Poidc` et la configuration Keycloak A08 pour la démonstration authentifiée.

1. Sur cette base de test uniquement, charger `src/test/resources/acces/R__demandes.sql` puis `src/test/resources/pieces/R__types_pieces.sql`. Prévoir les sujets Keycloak fictifs finissant par 006 (RESPONSABLE_SERVICE) et 003 (INSTRUCTEUR), comme dans le premier script.
2. Ouvrir `/municity/connexion` puis `/municity/completude?numero=MC-1001` avec le responsable. Constater l'attestation manquante et le dossier bloqué. Sur MC-1002, aucune affectation ne permet d'accorder la dérogation.
3. Sur MC-1001, essayer des espaces seuls, puis saisir une justification de test et accepter sous réserve.
4. Dans une autre session, ouvrir MC-1001 avec l'instructeur après quelques secondes. Vérifier l'alerte et l'absence de formulaire de dérogation. L'accès direct à MC-1002 doit renvoyer 404.
5. Contrôler la livraison sans afficher les motifs ni les données du citoyen.

```sql
SELECT id, tentatives, publiee_le, recue_le
FROM derogation_completude
ORDER BY accordee_le DESC;
```
