# Modèle du cœur municipal · A02

Le cœur répond à trois questions. Qui demande un service et où ? Quelles pièces faut-il déposer ? Quel agent peut instruire ou signer ? Les trois vues UML décrivent le même modèle cible PostgreSQL 16 / JPA. Une classe répétée désigne la même table.

## 1. Citoyens, guichets et réservations

```mermaid
classDiagram
    Foyer "1" -- "1..*" Citoyen : regroupe
    Citoyen *-- Adresse
    Citoyen "1" -- "0..*" RendezVous : reserve
    Creneau "1" -- "0..*" RendezVous : accueille
    Annexe "1" -- "0..*" Creneau : ouvre
    Service "1" -- "0..*" Creneau : assure
    Citoyen "1" -- "0..*" Attente : demande
    Creneau "1" -- "0..*" Attente : concerne
    Attente "0..1" -- "0..1" RendezVous : donneLieuA
```

Exemple de lecture : chaque rendez-vous concerne exactement un citoyen et un créneau. Un créneau peut avoir plusieurs réservations dans son historique, même avec une capacité de 1.

### Dictionnaire des tables

Chaque entité possède une clé primaire UUID `id` sauf indication contraire. Les colonnes en `_id` référencent la clé primaire de la table correspondante dans le cœur. Le suffixe `?` indique une valeur facultative. Les identifiants publics sont des chaînes opaques dans les DTO. Les dates avec heure utilisent `timestamptz`, les montants `numeric(12,2)` en MAD.

| Table | Colonnes principales et contraintes |
| --- | --- |
| foyer | reference unique |
| citoyen | foyer_id, sub_keycloak unique, cin unique, nom, prenom, email, adresse intégrée (rue, ville, code postal), archive_le?, suspension_jusqua?, version |
| annexe | code unique, nom, adresse intégrée |
| service | code unique, nom |
| creneau | annexe_id, service_id, debut, fin, capacite positive, version. Fin après début. |
| rendez_vous | citoyen_id, creneau_id, attente_id? unique, statut, reserve_le, confirme_le?, version |
| attente | citoyen_id, creneau_id, inscrit_le, statut, propose_le?, expire_le?, version |

### Réservation au guichet (A04, F-06)

La [migration V2](../../src/main/resources/db/migration/V2__reservation_guichet.sql) ajoute le minimum nécessaire à la réservation. Un créneau appartient à une annexe. Un rendez-vous lie le citoyen au créneau et porte un numéro de place. Le foyer, le catalogue des services et les offres de la liste d’attente restent à intégrer.

[`ReservationService.reserver(citoyenId, creneauId)`](../../src/main/java/ma/municity/service/ReservationService.java) s’exécute dans une transaction JTA `REQUIRED`. Le service verrouille le citoyen puis le créneau avec `PESSIMISTIC_WRITE`. Après l’attente, il vérifie que le créneau n’a pas commencé et relit les places réservées ou confirmées. Il attribue le premier numéro libre et renvoie l’UUID du rendez-vous.

Pour un créneau de deux places, si la première est annulée et la seconde confirmée, la réservation suivante reprend le numéro 1. La ligne annulée reste dans l’historique. Deux index uniques partiels interdisent la double attribution d’un numéro et la double réservation d’un citoyen sur le même créneau. La clé étrangère sur `(creneau_id, capacite_creneau)` garantit que la borne du numéro de place correspond à la capacité réelle.

Si deux citoyens demandent la dernière place, le second attend la fin de la première transaction. Après validation, il reçoit `CRENEAU_COMPLET`. Après rollback, il peut réserver. Un doublon du même citoyen produit `DEJA_RESERVE`. L’interface A05 traduira ces deux conflits en HTTP 409 avec le message de `ReservationRefusee`.

Pour reproduire RM-07, démarrer Docker et lancer la commande suivante avec Java 21 depuis la racine du dépôt.

```powershell
mvn "-Dit.test=RM07Test" verify
```

[`RM07Test`](../../src/test/java/ma/municity/service/RM07Test.java) charge un [jeu fictif](../../src/test/resources/fixtures/R__guichet.sql) dans PostgreSQL 16 via Testcontainers. Il utilise deux transactions Hibernate indépendantes, vérifie que les deux attendent le verrou, puis compare l’unique ligne validée avec le résultat du gagnant. Les données de test sont absentes du WAR. Le rapport se trouve dans `target/failsafe-reports/ma.municity.service.RM07Test.txt`.

### Règles du modèle cible

**RM-01.** À H−48, libérer chaque réservation encore non confirmée. Sous verrou du créneau, proposer la place à la première inscription compatible de l’annexe, triée par `inscrit_le, id`. L’offre réserve une place pendant 12 h au maximum, sans dépasser le début du créneau. À confirmation, convertir l’offre en rendez-vous confirmé dans la même transaction. À expiration, passer au suivant. Une offre reste distincte d’une réservation non confirmée pour éviter que le contrôle H−48 la libère immédiatement.

**RM-06 et RM-07.** Verrouiller le citoyen puis le créneau avant de recompter les réservations actives et les offres en cours. Réserver seulement si une place reste disponible. Un index unique partiel sur le couple citoyen/créneau interdit deux réservations actives du même citoyen. Un conflit renvoie 409. Limites par citoyen : deux rendez-vous à venir et cinq demandes en cours. Au quatrième rendez-vous manqué en six mois, suspendre la réservation en ligne pendant trois mois. Conserver les absences pour calculer cette fenêtre.

## 2. Catalogue, demandes et justificatifs

```mermaid
classDiagram
    Service "1" -- "0..*" Demarche : instruit
    Demarche "1" -- "0..*" ExigencePiece
    TypePiece "1" -- "0..*" ExigencePiece
    Demarche "1" -- "0..*" Demande
    Citoyen "1" -- "0..*" Demande : depose
    Annexe "1" -- "0..*" Demande : recoit
    Demande <|-- DemandeDocument
    Demande <|-- DemandeAutorisation
    Demande "1" -- "0..*" PieceJustificative
    TypePiece "1" -- "0..*" PieceJustificative
    Demande "1" -- "0..*" Derogation
    Agent "1" -- "0..*" Derogation : justifie
```

| Table | Colonnes principales et contraintes |
| --- | --- |
| demarche | service_id, code, revision, libelle, delai_jours, frais_mad, active. Couple code/révision unique. |
| type_piece | code unique, libelle |
| exigence_piece | demarche_id, type_piece_id, obligatoire. Couple unique. Association N–N enrichie. |
| demande | numero unique, citoyen_id, annexe_id, demarche_id, statut, cree_le, depose_le?, echeance?, frais_mad, version |
| demande_document | id également FK vers demande, nombre_exemplaires |
| demande_autorisation | id également FK vers demande, objet, commerciale |
| piece_justificative | demande_id, type_piece_id, cle_stockage unique, mime, taille_octets, expire_le?, depose_le |
| derogation | demande_id, responsable_id → agent, justification non vide, accordee_le |

Une demande suit une révision figée du catalogue. Au dépôt, enregistrer les frais et l’échéance pour préserver l’historique. Pour F-05, paginer les requêtes Criteria API après filtrage des droits. Indexer notamment `(citoyen_id, statut)` et `(annexe_id, statut, depose_le)`.

**RM-02.** Comparer chaque exigence obligatoire aux pièces valides de la demande. Une pièce manquante ou expirée bloque le dépôt, sauf justification du responsable du service, tracée et signalée à l’instructeur. La liste officielle des pièces dépend de la variante. Contrôler le contenu réel des PDF, JPG et PNG, avec un maximum de 10 Mo par pièce. Les fichiers renommés aléatoirement restent hors base et hors racine web.

## 3. Instruction, signature et délivrance

```mermaid
classDiagram
    Service "1" -- "0..*" Agent
    Annexe "1" -- "0..*" Agent
    Demande "1" -- "0..*" Affectation
    Agent "1" -- "0..*" Affectation : instruit
    Demande "1" -- "0..*" Avis
    Service "1" -- "0..*" Avis : donne
    Demande "1" -- "0..*" Decision
    Agent "1" -- "0..*" Decision : signe
    Agent "1" -- "0..*" Delegation : delegue
    Agent "1" -- "0..*" Delegation : recoit
    Delegation "0..1" -- "0..*" Decision : autorise
    Decision "1" -- "0..1" DocumentDelivre : produit
```

| Table | Colonnes principales et contraintes |
| --- | --- |
| agent | sub_keycloak unique, service_id, annexe_id, nom, actif, version |
| affectation | demande_id, instructeur_id → agent, debut, fin?, proposition?. Une seule ligne ouverte par demande. |
| avis | demande_id, service_id, contenu, rendu_le |
| delegation | responsable_id et instructeur_id → agent, service_id, debut, fin_exclusive, revoquee_le?. Deux agents distincts. |
| decision | demande_id, signataire_id → agent, delegation_id?, nature, motif?, signee_le |
| document_delivre | decision_id unique, numero unique, cle_stockage, reference_qr unique, emis_le, remis_le? |
| journal_audit | acteur_sub, action, type_entite, reference_entite, horodatage, ip, resultat, correlation_id. Référence générique conservée après archivage. |
| evenement_sortant | id = eventId, type, contenu_json, cree_le, publie_le?, tentatives. File transactionnelle du cœur. |

- **Affectation.** Verrouiller l’instructeur et la demande, vérifier le plafond de 40 dossiers actifs, puis insérer l’affectation. L’index unique partiel sur `demande_id` pour `fin IS NULL` tranche une prise concurrente. Tester les deux courses dans RM07Test.
- **F-13 et F-35.** Un complément garde le dossier ouvert. Un refus exige un motif. Seul un accord permet de générer le PDF. Vérifier à chaque accès le service, l’affectation ou la délégation active de 1 à 30 jours. Conserver l’identité du signataire réel. Pour une autorisation commerciale, interroger le service fiscal avant accord (RM-04).
- **RM-08.** Un intercepteur trace chaque lecture et modification des dossiers, pièces et documents, ainsi que les délégations et les refus. Le compte applicatif peut insérer des traces, sans droit de modification ni de suppression. L’accès ADMIN au journal ne donne aucun droit sur les justificatifs.
- **JPA.** Utiliser `@Embeddable` pour Adresse, `@Inheritance(JOINED)` pour Demande, `@OneToOne` pour le document d’une décision et `@Version` pour les écritures concurrentes. Initialiser les dates de création via `@PrePersist`. Les relations N–1 portent les clés étrangères.

## Frontières avec les services de Chaymae

| Propriétaire | Données et échanges avec le cœur |
| --- | --- |
| Keycloak | Identifiants de connexion et rôles. Le cœur associe le sujet authentifié à un agent ou citoyen et contrôle les droits sur chaque ressource. |
| tax-service | Assiettes, avis, pénalités et éligibilité. Au-delà de 12 mois d’impayé, interdire l’autorisation commerciale. En cas de panne, suspendre la décision. |
| payment-service et registre SOAP | Le cœur fournit le montant dû du dossier. Le service de paiement vérifie la situation du foyer via SOAP et détient exonérations, paiements et quittances. |
| notification-service | Consomme les [rendez-vous](../contracts/appointments.md) et [décisions](../contracts/decisions.md), conserve les événements traités et l’historique lu/non lu. |

Aucune clé étrangère entre bases. Pour l’historique citoyen, agréger les DTO autorisés par API. Les exemples utilisent des identifiants fictifs.
