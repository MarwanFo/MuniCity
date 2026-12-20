# MuniCity

MuniCity est un projet d’administration municipale en ligne réalisé en binôme dans le cadre du module de programmation distribuée J2EE / Jakarta EE. Le parcours prévu permet à un citoyen de prendre rendez-vous, de déposer un dossier, de régler les frais et de récupérer un document vérifiable par QR code.

**État actuel** — Le dépôt contient le cœur Jakarta EE 10 et sa page d’accueil JSP. Cette première version se lance sur WildFly sans base de données ni compte utilisateur. Le [Kanban du binôme](https://github.com/users/MarwanFo/projects/2/views/1) suit l’avancement des fonctionnalités sur huit semaines.

## Lancer le cœur en local

Prérequis sous Windows : Git, un JDK 21 référencé par `JAVA_HOME`, Maven 3.9+ et WildFly 31+ extrait sur le poste. Les commandes ci-dessous utilisent PowerShell.

### 1. Récupérer le projet et construire le WAR

Pour un premier lancement, cloner la branche d’intégration.

```powershell
git clone --branch develop https://github.com/MarwanFo/MuniCity.git
Set-Location MuniCity
```

Depuis le dossier contenant [pom.xml](pom.xml), vérifier que Maven indique Java 21 puis lancer la construction.

```powershell
mvn -v
mvn clean verify
```

Le résultat attendu est `BUILD SUCCESS` avec le fichier `target\municity.war`. À ce stade, Maven affiche `No tests to run`. La vérification de la page se fait après le déploiement.

### 2. Déployer sur WildFly

Adapter la première ligne au dossier qui contient les répertoires `bin` et `standalone`. Si WildFly tourne déjà, exécuter uniquement les deux premières lignes.

```powershell
$wildFly = 'C:\dev\wildfly'
Copy-Item .\target\municity.war "$wildFly\standalone\deployments\"
& "$wildFly\bin\standalone.bat"
```

Attendre que WildFly confirme le déploiement de `municity.war`, puis ouvrir [http://localhost:8080/municity/](http://localhost:8080/municity/). La page doit afficher **Bienvenue sur MuniCity**. Pour vérifier la réponse dans un deuxième terminal, lancer la commande suivante.

```powershell
curl.exe -fsS -w "HTTP %{http_code}" http://localhost:8080/municity/
```

Le résultat attendu est le HTML de la page suivi de `HTTP 200`. Pour arrêter le serveur lancé depuis PowerShell, utiliser `Ctrl+C` dans le premier terminal.

## Répartition du travail

| Responsable | Fonctionnalités | Responsabilités techniques |
| --- | --- | --- |
| [Marwan · @MarwanFo](https://github.com/MarwanFo/MuniCity/issues?q=is%3Aissue+assignee%3AMarwanFo) | Citoyens et démarches (F-01 à F-05), rendez-vous et dépôt (F-06 à F-10), instruction et délivrance (F-11 à F-14), administration, audit et délégation (F-33 à F-35) | Servlets, JSP/JSTL, JPA, EJB, sécurité du cœur, émission JMS, image WildFly et CI/CD GitHub Actions. Tests RM-01, RM-02, RM-06, RM-07 et RM-08. |
| [Chaymae Bentaleb · @chaybentaleb](https://github.com/MarwanFo/MuniCity/issues?q=is%3Aissue+assignee%3Achaybentaleb) | Taxes locales (F-15 à F-18), paiements et quittances (F-22 à F-24), notifications (F-25 à F-27) | Microservices et écrans associés, simulateur SOAP, consommation JMS, WebSocket, Keycloak, API Gateway, Docker Compose et supervision. Tests RM-03 et RM-04. |

Chaque membre écrit les tests et la documentation de ses composants et relit les pull requests de l’autre. Le binôme valide ensemble les contrats d’API, les événements JMS et les scénarios de bout en bout.

## Architecture cible du binôme

```mermaid
flowchart LR
    Web[Navigateur] --> Gateway[API Gateway]
    Gateway -->|Identité et jetons| KC[Keycloak]
    Gateway --> Core[Cœur Jakarta EE sur WildFly]
    Gateway --> Taxes[tax-service]
    Gateway --> Paiements[payment-service]
    Gateway --> Notifications[notification-service]
    Core -->|Éligibilité fiscale| Taxes
    Core -->|Frais de dossier| Paiements
    Paiements -->|SOAP| Registre[Simulateur Registre national]
    Core -->|Événements JMS| Broker[ActiveMQ Artemis]
    Taxes --> Broker
    Paiements --> Broker
    Broker --> Notifications
    Notifications --> Mail[MailHog]
    Notifications -->|WebSocket via la passerelle| Web
```

Chaque composant persistant gère sa propre base. Les échanges synchrones utilisent des DTO sur les API REST versionnées sous `/api/v1`, sauf l’appel SOAP au registre national.

**Premier scénario d’intégration** — Marwan enregistre un rendez-vous et publie l’événement `AppointmentBooked`. Le service de Chaymae consomme le message et envoie une confirmation dans MailHog. Le binôme vérifie qu’une nouvelle tentative sur le même créneau et le rejeu du message laissent une seule réservation et un seul courriel.

## Suivre une contribution

1. Choisir une [issue du dépôt](https://github.com/MarwanFo/MuniCity/issues) et déplacer sa carte de **À faire** vers **En cours**. Le préfixe `[S1]` à `[S8]` indique la semaine prévue.
2. Partir de `develop` à jour et créer une branche `feature/F-xx-description` ou `fix/description`. Référencer le numéro de l’issue dans le commit.
3. Ouvrir une pull request vers `develop` avec les étapes de vérification. Passer la carte en **En revue** et demander la relecture de l’autre membre.
4. Après approbation, réussite des contrôles CI configurés et fusion, déplacer la carte vers **Terminé**. Les livraisons passent par une pull request de `develop` vers `main`, branche protégée.

Les jalons prévus sont `v0.1.0` en semaine 4, `v0.2.0` en semaine 6 et `v1.0.0` en semaine 8. Le guide de livraison inclura le lancement Docker Compose, les URL des services, les comptes de démonstration par rôle, les badges CI et la vidéo dès leur publication.
