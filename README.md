# MuniCity

MuniCity est un projet d’administration municipale en ligne réalisé en binôme dans le cadre du module de programmation distribuée J2EE / Jakarta EE. Le parcours prévu permet à un citoyen de prendre rendez-vous, de déposer un dossier, de régler les frais et de récupérer un document vérifiable par QR code.

Le cœur Jakarta EE 10 affiche les créneaux des annexes et gère les réservations sur WildFly avec PostgreSQL 16. Le [Kanban du binôme](https://github.com/users/MarwanFo/projects/2/views/1) suit l’avancement des fonctionnalités sur huit semaines.

## Démarrer la plateforme intégrée

Depuis la racine de cette branche, avec Docker Desktop en mode conteneurs Linux, lancer

```powershell
docker compose up -d
```

Le premier démarrage télécharge les images et compile les six modules. Suivre le démarrage avec `docker compose ps -a`. Les tâches `init` et `seed` se terminent avec le code 0. Attendre que la Gateway soit en bonne santé avant d’ouvrir [le portail](http://127.0.0.1:8090/municity/). Utiliser exactement cette adresse pour la redirection Keycloak.

Le projet Compose `municity-local` génère les secrets dans des volumes locaux. Pour afficher le mot de passe des comptes fictifs dans un terminal privé, exécuter

```powershell
docker compose run --rm --no-deps -T init cat /private/demo
```

Les deux citoyens utilisent `citoyen.demo` et `citoyen2.demo`. Les agents utilisent `instructeur.demo`, `responsable.demo`, `guichet.demo`, `regisseur.demo`, `voirie.demo` ou `admin.demo`. Ouvrir deux profils de navigateur pour tester la concurrence. Le portail local utilise le client confidentiel `portal-local` de Keycloak pour Jakarta Security 3.0. Le client `municity-core` exige PKCE S256 pour les essais d’API.

| Service | Accès local |
| --- | --- |
| Gateway | [Santé](http://127.0.0.1:8090/actuator/health) |
| Keycloak | [Realm MuniCity](http://127.0.0.1:8180/realms/municity/.well-known/openid-configuration) |
| MailHog | [Courriels de test](http://127.0.0.1:8025/) |
| Registre SOAP | [WSDL](http://127.0.0.1:8095/ws/registry?wsdl) |
| Prometheus | [Cibles](http://127.0.0.1:9090/targets) |
| Grafana | [Tableau MuniCity](http://127.0.0.1:3000/d/municity-overview) |

Pour Grafana, utiliser `admin` et remplacer `/private/demo` par `/private/grafana` dans la commande ci-dessus. Les API de taxes, de paiements et de notifications passent par la Gateway sous `/api/v1` avec un jeton Bearer.

Pour arrêter la plateforme en conservant les données et les secrets, utiliser `docker compose down`. Relancer avec la commande de démarrage. Après modification du code, ajouter `--build` pour reconstruire les images concernées.

## Lancer le cœur seul en local

Les exemples utilisent PowerShell et Docker Desktop en mode conteneurs Linux. Le lancement avec Docker nécessite uniquement Git et Docker. Pour compiler sur le poste, installer également un JDK 21 référencé par `JAVA_HOME` et Maven 3.9+.

### 1. Récupérer le projet

Pour un premier lancement, cloner la branche d’intégration.

```powershell
git clone --branch develop https://github.com/MarwanFo/MuniCity.git
Set-Location MuniCity
```

Exécuter les commandes suivantes depuis le dossier contenant [pom.xml](pom.xml).

### 2. Démarrer le cœur et sa base de développement

Pour un premier essai isolé, construire l’image, créer un réseau et démarrer PostgreSQL. Le mot de passe aléatoire reste dans la session et la configuration des conteneurs locaux. Le port de la base est publié uniquement sur la boucle locale pour permettre aussi le lancement depuis un IDE.

```powershell
docker build -t municity-core:local .
docker network create municity-local
$env:POSTGRES_PASSWORD = [guid]::NewGuid().ToString('N')
docker run -d --name municity-db --network municity-local -p 127.0.0.1:5432:5432 -e POSTGRES_USER=municity -e POSTGRES_PASSWORD postgres:16-alpine
docker exec municity-db pg_isready -h 127.0.0.1 -U municity
```

Attendre `accepting connections` en répétant la dernière commande. Dans le même terminal, lancer le cœur.

```powershell
$env:MUNICITY_DB_URL = 'jdbc:postgresql://municity-db:5432/municity'
$env:MUNICITY_DB_USER = 'municity'
$env:MUNICITY_DB_PASSWORD = $env:POSTGRES_PASSWORD
docker run -d --name municity-core --network municity-local -p 127.0.0.1:8080:8080 -e MUNICITY_DB_URL -e MUNICITY_DB_USER -e MUNICITY_DB_PASSWORD municity-core:local
docker inspect --format '{{.State.Health.Status}}' municity-core
```

Quand le statut passe de `starting` à `healthy`, ouvrir [MuniCity](http://localhost:8080/municity/) ou [Rendez-vous au guichet](http://localhost:8080/municity/rendez-vous). Sur une base vierge, la page affiche « Aucun créneau prévu ». Pour diagnostiquer un échec, consulter `docker logs municity-core`.

Les horaires sont publics. Réserver exige un compte citoyen authentifié. Le raccordement à Keycloak dépend de B04 et devra fournir le `sub` du citoyen comme nom du principal WildFly. Le serveur recherche ce sujet dans `citoyen.sub_keycloak`. Le formulaire transmet seulement le créneau choisi et un jeton CSRF.

Pour suspendre cet environnement, exécuter `docker stop municity-core municity-db`. Pour le reprendre, lancer `docker start municity-db`, attendre que PostgreSQL soit prêt, puis lancer `docker start municity-core`. Les commandes de création sont réservées au premier lancement.

### 3. Vérifier le projet avec Maven

Docker doit être démarré pour le test d’intégration. Testcontainers crée sa propre base éphémère.

```powershell
mvn -v
mvn clean verify
```

Vérifier que Maven utilise Java 21. La commande `verify` exécute les tests JUnit 5 et Mockito, applique deux fois les migrations sur PostgreSQL et vérifie la conservation des données. JaCoCo impose au moins 60 % de couverture des lignes. Consulter `target/site/jacoco/index.html`. Pour les seuls tests unitaires, utiliser `mvn test`.

### 4. Tester une réservation à deux dans des navigateurs distincts

Avec Docker et le JDK 21, lancer depuis la racine de la branche A05 ou après son intégration.

```powershell
docker build -t municity-core:a05 .
mvn "-Dit.test=RM07Test,ReservationNavigateur" verify
```

Le test démarre une base PostgreSQL temporaire et deux serveurs accessibles uniquement sur la boucle locale. Chaque serveur utilise une copie du WAR avec une identité de test distincte. Le WAR de livraison et la base de développement restent intacts.

1. Ouvrir les deux liens imprimés par Maven pour Amal et Bilal dans deux navigateurs avant de réserver. Conserver le nom d’hôte et le port de chaque lien pour garder les sessions séparées.
2. Chez Amal, choisir le créneau avec une seule place. Actualiser la confirmation. La référence reste identique et le créneau affiche « Déjà réservé ».
3. Chez Bilal, cliquer sur le même créneau depuis la page ouverte avant la réservation. Le serveur répond en HTTP 409 avec un message de conflit et les horaires actualisés.
4. Copier uniquement la partie `?reservation=…` du lien de confirmation d’Amal et l’ajouter à l’URL de Bilal, en conservant son port. La réponse HTTP 404 préserve la confidentialité de la réservation.

Les serveurs s’arrêtent après cinq minutes. Ce test simule les identités et ne valide pas la connexion Keycloak. Le test automatisé `RM07Test` vérifie la concurrence en base.

### Alternative pour Eclipse ou IntelliJ : déployer le WAR sur WildFly

Utiliser une distribution WildFly dédiée (testée avec 42.0.1.Final sous Windows). Garder PostgreSQL actif et libérer le port 8080 avec `docker stop municity-core` si nécessaire. Après `mvn clean verify`, serveur arrêté, préparer le profil une seule fois depuis la racine du projet.

```powershell
$wildFly = 'C:\dev\wildfly'
$config = "$wildFly\standalone\configuration"
Copy-Item "$config\standalone.xml" "$config\standalone-municity.xml"
& "$wildFly\bin\jboss-cli.bat" --file=src/main/wildfly/configure.cli
```

Configurer les trois variables dans le processus qui lance WildFly. Pour la base créée en étape 2, utiliser le même terminal PowerShell.

```powershell
$env:MUNICITY_DB_URL = 'jdbc:postgresql://127.0.0.1:5432/municity'
$env:MUNICITY_DB_USER = 'municity'
$env:MUNICITY_DB_PASSWORD = $env:POSTGRES_PASSWORD
Copy-Item .\target\municity.war "$wildFly\standalone\deployments\"
& "$wildFly\bin\standalone.bat" -c standalone-municity.xml
```

Dans un IDE, sélectionner le même profil `standalone-municity.xml` et déployer `target/municity.war` une seule fois. Pour un lancement depuis PowerShell, vérifier le déploiement dans un deuxième terminal, puis utiliser `Ctrl+C` dans le premier pour arrêter le serveur.

```powershell
curl.exe -fsS http://127.0.0.1:9990/health/ready
curl.exe -fsS http://localhost:8080/municity/
```

## Intégration du cœur dans Compose (B03 et B06)

| Paramètre | Valeur attendue |
| --- | --- |
| Construction | Contexte à la racine, fichier `Dockerfile`. WildFly EE 10 41.0.1.Final et JRE 21, utilisateur `1000:1000`. |
| Base dédiée | PostgreSQL 16 prêt avant le démarrage du cœur. L’utilisateur doit pouvoir créer les tables dans le schéma `public`. |
| `MUNICITY_DB_URL` | URL JDBC, par exemple `jdbc:postgresql://municity-db:5432/municity`. Adapter le nom DNS au service PostgreSQL du réseau Compose. |
| `MUNICITY_DB_USER`, `MUNICITY_DB_PASSWORD` | Identifiants de la base du cœur fournis à l’exécution. |
| HTTP | Port interne `8080`, contexte `/municity/`. |
| Santé | Réutiliser le `HEALTHCHECK` de l’image et la condition `service_healthy`. Le port de gestion 9990 reste interne. |

La sonde `municity-db` vérifie l’accès à la table `annexe` via l’unité JPA `municity` et la datasource JTA `java:jboss/datasources/MuniCityDS`. La route `/health/ready` répond 200 si le déploiement et la base sont prêts, 503 en cas de perte de la base. Depuis Docker, consulter la réponse avec `docker exec municity-core curl -sS http://127.0.0.1:9990/health/ready`.

Flyway applique les [migrations SQL](src/main/resources/db/migration) au démarrage. Pour faire évoluer le schéma, ajouter un fichier versionné suivant le modèle `V2__description.sql`. Garder les scripts déjà appliqués intacts. La [CI](.github/workflows/ci.yml) vérifie le module et le démarrage de l’image sur chaque PR et chaque push vers `develop`.

## Répartition du travail

| Responsable | Fonctionnalités | Responsabilités techniques |
| --- | --- | --- |
| [Marwan · @MarwanFo](https://github.com/MarwanFo/MuniCity/issues?q=is%3Aissue+assignee%3AMarwanFo) | Citoyens et démarches (F-01 à F-05), rendez-vous et dépôt (F-06 à F-10), instruction et délivrance (F-11 à F-14), administration, audit et délégation (F-33 à F-35) | Servlets, JSP/JSTL, JPA, EJB, sécurité du cœur, émission JMS, image WildFly et CI/CD GitHub Actions. Tests RM-01, RM-02, RM-06, RM-07 et RM-08. |
| [Chaymae Bentaleb · @chaybentaleb](https://github.com/MarwanFo/MuniCity/issues?q=is%3Aissue+assignee%3Achaybentaleb) | Taxes locales (F-15 à F-18), paiements et quittances (F-22 à F-24), notifications (F-25 à F-27) | Microservices et écrans associés, simulateur SOAP, consommation JMS, WebSocket, Keycloak, API Gateway, Docker Compose et supervision. Tests RM-03 et RM-04. |

Chaque membre écrit les tests et la documentation de ses composants et relit les pull requests de l’autre. Le binôme valide ensemble les contrats d’API, les événements JMS et les scénarios de bout en bout.

## Architecture cible du binôme

La [contribution au rapport](docs/rapport/partie-marwan.md) présente les cas d’utilisation, le modèle et RM-01. Le [guide de transfert](docs/rapport/transfert-reservation.md) détaille la démonstration de concurrence sur la branche A05.

Vidéo de démonstration du binôme : lien à ajouter après enregistrement et vérification des droits d’accès.

Les comptes par rôle et leurs instructions seront documentés après validation du realm partagé. Les identités fictives de la démonstration A05 sont créées dans son environnement de test.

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

Le [guide de CI et de livraison](docs/core/ci-livraison.md) décrit les contrôles bloquants, les variables SonarCloud, les rapports GitHub Actions et les noms d’images GHCR à vérifier avec le Compose de production.

1. Choisir une [issue du dépôt](https://github.com/MarwanFo/MuniCity/issues) et déplacer sa carte de **À faire** vers **En cours**. Le préfixe `[S1]` à `[S8]` indique la semaine prévue.
2. Partir de `develop` à jour et créer une branche `feature/F-xx-description` ou `fix/description`. Référencer le numéro de l’issue dans le commit.
3. Ouvrir une pull request vers `develop` avec les étapes de vérification. Passer la carte en **En revue** et demander la relecture de l’autre membre.
4. Après approbation, réussite des contrôles CI configurés et fusion, déplacer la carte vers **Terminé**. Les livraisons passent par une pull request de `develop` vers `main`, branche protégée.

Les jalons prévus sont `v0.1.0` en semaine 4, `v0.2.0` en semaine 6 et `v1.0.0` en semaine 8. Le guide de livraison inclura le lancement Docker Compose, les URL des services, les comptes de démonstration par rôle, les badges CI et la vidéo dès leur publication.
