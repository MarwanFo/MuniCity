# F-01 · Mon compte citoyen

Le citoyen utilise `/municity/mon-compte`. Cette page permet de créer ou de compléter un profil municipal, de corriger ses informations et de l'archiver. Keycloak conserve la gestion des identifiants de connexion.

## Identité et droits

Le principal authentifié doit avoir pour nom le `sub` Keycloak et le rôle `CITOYEN`. La création exige en plus un contexte Jakarta Security OpenID Connect avec le même sujet, une adresse `email` et la valeur booléenne `email_verified=true`. L'intégration du realm et du mécanisme de connexion relève de B04 et A08. Sans identité, le serveur renvoie 401. Aucun mode de démonstration ne contourne cette règle dans le WAR.

Le servlet refuse les sélecteurs de compte tiers et vérifie le jeton CSRF lié à la session et au sujet. L'EJB recherche le compte par le principal du conteneur à chaque opération. Le formulaire ne détermine jamais le propriétaire. Le serveur vérifie la version sous verrou avant modification ou archivage. Une page périmée donne une réponse 409.

## Données

- La CIN est normalisée en majuscules et reste unique après archivage. Le formulaire accepte une valeur alphanumérique de 32 caractères au plus et un code postal marocain à cinq chiffres.
- La composition déclarée du foyer indique le nombre d'adultes et de mineurs, titulaire compris. Chaque compte possède sa déclaration. Le rapprochement de plusieurs comptes avec un même foyer officiel attend les règles du registre national. La déclaration seule ne donne aucun droit à une exonération.
- Les profils de la migration V2 conservent leur identifiant et leurs réservations. Les nouveaux champs restent vides jusqu'à la première saisie complète.
- L'archivage renseigne `archive_le`. Le profil n'est plus modifiable et toute nouvelle réservation est refusée. Les anciens rendez-vous restent en base. L'archivage municipal ne désactive pas le compte Keycloak.

## Vérification

Depuis la racine, avec Docker et un JDK 21 disponibles, exécuter les tests avec PostgreSQL 16 temporaire et des identités simulées.

```powershell
mvn -B -ntp clean verify
```

`CompteCitoyenIT` vérifie la création, l'isolation par sujet, la CIN unique, la modification du foyer, les versions périmées et la préservation de l'historique. `CompteCitoyenServletTest` vérifie les contrôles HTTP, le jeton, la confirmation et la redirection.

**Ordre de déploiement.** La migration V3 appartient à A06. Pendant les revues parallèles, tester F-01 sur une base jetable. Pour une base partagée, intégrer V3 avant V4 afin que Flyway applique les deux migrations dans l'ordre.

Après intégration de B04 et A08, se connecter avec un citoyen de test et créer son profil. Ouvrir la même page dans deux onglets. Modifier le foyer dans le premier puis enregistrer dans le second pour vérifier le conflit. Recharger, archiver le compte et vérifier la conservation du rendez-vous en base. Avec un second citoyen, vérifier que l'ajout de `?citoyenId=autre` renvoie 403.
