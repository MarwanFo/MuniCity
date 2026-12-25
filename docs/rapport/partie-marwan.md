# Rapport MuniCity — contribution de Marwan

Document de travail pour le rapport commun. Les fonctionnalités des PR ouvertes sont décrites comme contributions proposées. Le bilan personnel et les résultats de la démonstration croisée restent à compléter par les personnes concernées.

## Objectif et périmètre

MuniCity vise à simplifier les démarches municipales. Le citoyen prend rendez-vous, dépose un dossier et suit son traitement. Les agents instruisent les demandes et délivrent les documents. Le cœur Jakarta EE porte les parcours municipaux. Les services du binôme doivent notamment fournir identité, paiement et notifications.

## Cas d’utilisation

```mermaid
flowchart LR
    C[Citoyen] --> R[Réserver un rendez-vous]
    C --> D[Déposer et suivre une demande]
    C --> T[Télécharger son document]
    I[Instructeur] --> A[Instruire un dossier affecté]
    M[Responsable] --> S[Signer une décision]
    M --> G[Accorder une dérogation]
    ADM[Administrateur] --> P[Gérer les référentiels]
    ADM --> J[Consulter le journal d'audit]
```

La réservation concurrente est intégrée dans develop. L’interface de réservation et les autres parcours figurent dans des PR distinctes en attente d’intégration. Les scénarios complets avec les services du binôme restent à valider.

## Modèle métier

```mermaid
classDiagram
    Citoyen "1" --> "0..1" Foyer
    Citoyen "1" --> "*" RendezVous
    Annexe "1" --> "*" Creneau
    Creneau "1" --> "*" RendezVous
    Citoyen "1" --> "*" Demande
    Annexe "1" --> "*" Demande
    Demarche "1" --> "*" Demande
    ServiceMunicipal "1" --> "*" Demarche
    Demarche "1" --> "*" ExigencePiece
    ExigencePiece "*" --> "1" TypePiece
    Demande "1" --> "*" PieceJustificative
    Demande "1" --> "*" Affectation
```

Ce diagramme représente le modèle cible issu des travaux A02 et A18. Les classes et migrations correspondantes se trouvent dans plusieurs PR. Leur cohérence finale doit être contrôlée après intégration.

## RM-01 — libération et liste d’attente

```mermaid
sequenceDiagram
    participant Timer as Minuteur
    participant Service as Service de liste d'attente
    participant DB as PostgreSQL
    participant JMS as Relais JMS
    Timer->>Service: Examiner les échéances
    Service->>DB: Verrouiller réservation et créneau
    Service->>DB: Libérer la place non confirmée
    Service->>DB: Proposer la place au premier citoyen éligible
    Service->>DB: Enregistrer l'événement dans la transaction
    Service-->>Timer: Terminer le traitement
    JMS->>DB: Lire les événements en attente
    JMS-->>JMS: Publier AppointmentOffered
```

La PR #66 décrit le contrôle à H−48, l'offre de 12 heures et le passage au citoyen suivant. Les tests RM01Test utilisent une horloge fixe et PostgreSQL. La confirmation du comportement avec l’interface intégrée et le consommateur de notifications reste à effectuer.

## Choix techniques du cœur

Les Servlets reçoivent les requêtes et les JSP présentent les écrans. Les services EJB portent les règles métier et leurs transactions. JPA associe les objets au schéma PostgreSQL, maintenu par Flyway. Pour la dernière place, ReservationService verrouille le citoyen puis le créneau, relit les places actives et persiste le rendez-vous. La contrainte unique en base complète ce contrôle. RM07Test exerce la concurrence sur deux transactions.

L’outbox proposée dans #55 enregistre les événements avec les changements métier et permet au relais JMS de reprendre après une panne. Le destinataire doit reconnaître les rejeux par identifiant d’événement.

## Sécurité et observabilité

La PR #59 propose l’authentification Keycloak, les contrôles par rôle et propriétaire, la protection CSRF et des journaux HTTP. Les fichiers justificatifs de #60 sont stockés hors de la racine web et l’accès est contrôlé. La PR #72 ajoute le journal d’audit et son export réservé à ADMIN. Les contrôles de bout en bout avec le realm partagé et la Gateway restent à rejouer après intégration.

## Intégration continue

La CI présente dans develop compile et teste le cœur, contrôle le seuil JaCoCo et construit l’image WildFly. La PR #65 propose la vérification des autres modules, SonarCloud, OWASP Dependency-Check, Trivy et la préparation des images GHCR. Les résultats des scans et du quality gate doivent être vérifiés sur la version intégrée.

## Difficultés et bilan individuel

Les accès concurrents demandent un contrôle transactionnel et une contrainte en base. Les nombreuses branches parallèles exigent une revue des migrations et des conflits avant fusion. Les intégrations Keycloak, JMS et services externes nécessitent des scénarios communs.

**À compléter personnellement par Marwan** — contribution précise, difficultés rencontrées, solutions comprises et compétences acquises. Ajouter les outils d’IA réellement utilisés et leur rôle, conformément au cahier des charges.

Le rapport final du binôme doit réunir les deux contributions, faire 15 à 25 pages et être relu par les deux membres. Ajouter les résultats validés de la démonstration et les références des livrables avant export PDF.
