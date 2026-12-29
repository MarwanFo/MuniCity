# A08 — Sécurité et portail MuniCity

## Démarrage du cœur

Utiliser JDK 21 et Docker. Le module WAR se construit à la racine.

| Commande | Usage |
| --- | --- |
| `mvn -B -ntp clean verify` | Tester hors connexion à un fournisseur. Sans profil OIDC, aucune identité de démonstration ne donne accès aux routes privées. |
| `mvn -B -ntp -Poidc clean verify` | Compiler aussi le mécanisme Jakarta Security, le retour de connexion et la déconnexion. |
| `docker build --build-arg OIDC=true -t municity-core:a08 .` | Construire une image WildFly à connecter au realm commun. |

Toujours utiliser `clean` lors d'un changement de profil. Le répertoire
`src/main/oidc` est ajouté aux sources uniquement avec le profil. L'image
utilise une configuration WildFly dédiée avec
[`integrated-jaspi=false`](https://docs.wildfly.org/32/WildFly_Elytron_Security.html).
Les comptes Keycloak ne sont pas dupliqués dans le fichier local des utilisateurs.

## Contrat de connexion à vérifier avec B04 et B07

En plus des variables de base de données, fournir au processus WildFly les paramètres suivants.

| Variable | Valeur |
| --- | --- |
| `MUNICITY_OIDC_ISSUER` | URL du realm, par exemple `https://identite.example.org/realms/municity` |
| `MUNICITY_OIDC_CLIENT_ID` | Client confidentiel du cœur avec flux par code activé |
| `MUNICITY_OIDC_CLIENT_SECRET` | Secret injecté à l'exécution, absent de Git et des arguments de construction |
| `MUNICITY_PUBLIC_URL` | Adresse publique du contexte, par exemple `https://portail.example.org/municity`, sans barre finale |

Les URL utilisent HTTPS. Le test isolé accepte HTTP sur `127.0.0.1`.
Le navigateur et WildFly doivent joindre le même issuer. Déclarer précisément
`<MUNICITY_PUBLIC_URL>/connexion` pour le retour de connexion et
`<MUNICITY_PUBLIC_URL>/` pour le retour de déconnexion. Sur le client, exposer
les rôles métier du realm sous forme de tableau de chaînes `groups` dans
le jeton d’identité et les informations utilisateur. Le nom du principal est
le `sub`, distinct de l'identifiant métier. L'application utilise
[Jakarta Security OpenID Connect](https://jakarta.ee/specifications/security/3.0/apidocs/jakarta.security/jakarta/security/enterprise/authentication/mechanism/http/openidauthenticationmechanismdefinition).
Le POST de déconnexion termine la session applicative. Confirmer également la
sortie sur la page Keycloak pour terminer le SSO.

Le client de connexion et celui d'administration F-33 ont des fonctions distinctes.
La passerelle devra préserver le contexte et le statut HTTPS auprès du serveur,
ainsi que l’identifiant de corrélation. Les routes API de ce module utilisent
la session authentifiée du cœur. Aucun rôle transmis en clair par un en-tête
du navigateur n'est accepté. Le routage externe et la validation du jeton par
la passerelle restent à intégrer avec B07.

## Autorisations

- `/municity/` et `/municity/demandes` partagent le tag `portail.tag`. FR et EN
  sont disponibles sur ces pages. Les liens dépendent des rôles et des servlets
  présents dans le WAR. Les vues des PR antérieures restent indépendantes.
- `GET /demandes` et `GET /api/v1/demandes` renvoient au plus 50 dossiers,
  filtrés avant la limite. Un numéro ajouté au chemin sélectionne une fiche.
  Une session absente donne 401. Un accès interdit ou un numéro inconnu donne
  403, avec trace HTTP sans paramètres, jeton ni contenu du formulaire.
- Pour un citoyen, la requête vérifie le propriétaire. Les agents doivent être
  actifs et rattachés à l’annexe. Le guichet reste dans son annexe. Le responsable
  voit ses dossiers dans son service. L’instructeur doit appartenir au service
  et avoir une affectation ou une délégation du responsable du dossier encore
  valide. Une délégation révoquée ou arrivée à sa borne de fin ne suffit pas.
- La régie de ce service reçoit seulement `numero` et `fraisMad`. Aucune réponse
  ne contient le foyer ni des pièces. Les rôles ADMIN ou TECHNICIEN_VOIRIE
  seuls ne donnent pas accès aux demandes.
- Les opérations de réservation contrôlent le rôle CITOYEN et la correspondance
  entre le sujet de session et le citoyen demandé. Les formulaires JSP ont
  chacun leur clé CSRF en session. Les filtres du cœur journalisent aussi les refus.
  Le journal d'audit persistant RM-08 relève de A17.

## Reproduire le contrôle

1. Utiliser une base isolée. V5 est la même migration que F-02. V7 crée les
   relations de lecture des demandes, des agents, des affectations et délégations.
   Sur une base partagée, intégrer V3 à V7 dans l'ordre. Les futurs écrans
   métier alimenteront ces tables, aucune donnée fictive n'est dans le WAR.
2. Le test `AccesDemandesIT` charge `src/test/resources/acces/R__demandes.sql`
   dans un PostgreSQL jetable. Pour une démo manuelle, charger ce fichier uniquement
   sur une base vierge migrée et associer les sujets fictifs aux comptes du realm
   de test. Les suffixes 001 et 002 correspondent aux citoyens, 003 à l'instructeur,
   004 à la régie et 006 au responsable.
3. Ouvrir `/municity/`, choisir EN et se connecter. Le premier citoyen peut
   lire `/municity/demandes/MC-1001`. Vérifier que MC-1002 renvoie 403 et que le
   journal contient le sujet, le chemin, le statut et la corrélation.
4. Tester la même URL avec le second citoyen. Dans la régie, vérifier l’absence
   des autres champs dans `/municity/api/v1/demandes`. Vérifier sur la base de test
   qu'un libellé contenant des balises est affiché en texte.
5. Vérifier le refus d'un POST sans CSRF, puis se déconnecter par le formulaire.
   Les données privées ne sont plus accessibles avec l'ancienne session.
