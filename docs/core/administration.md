# Administration municipale — F-33

Le point d’entrée du cœur est `/municity/admin`. Le servlet exige un principal
authentifié avec le rôle `ADMIN`. Les deux services EJB contrôlent aussi ce rôle.
La connexion OIDC et le provisionnement du realm commun relèvent de B04 et A08.
Cette branche ne contient ni compte par défaut, ni mécanisme de connexion de test.

## Données et archivage

- **Annexes** — créer et corriger une adresse, archiver ou réactiver une fiche.
  La réservation verrouille aussi l’annexe et refuse une nouvelle demande si
  l’annexe est archivée. Les rendez-vous antérieurs restent enregistrés.
- **Services** — archiver masque les démarches associées dans le catalogue F-02.
  Leur état propre est conservé. Seul un service actif accepte une publication.
- **Démarches** — le code est stable. Toute publication crée une révision avec
  ses frais en MAD, son délai en jours et les types de pièces facultatives ou
  obligatoires. Les deux listes contiennent des intitulés, un par ligne.
  Les fichiers personnels ne transitent jamais par le référentiel.
  L’ancienne version est désactivée dans la même transaction. Une modification
  concurrente renvoie HTTP 409. Recharger avant de refaire la modification.
- **Utilisateurs** — saisir un identifiant exact pour consulter le statut du
  compte et les attributions directes des sept rôles métier. Un compte est créé
  désactivé. Le mot de passe et les actions de première connexion sont gérés
  dans Keycloak. Un administrateur ne peut modifier ni son propre compte ni un
  compte de service.

V5 est identique à la migration de F-02. V6 introduit l’état et la version
des annexes et l’unicité des libellés de pièces sans distinction de casse.
Utiliser une base isolée pour cette branche. Sur la base commune, intégrer
les migrations V3 à V6 dans l’ordre. Vérifier les éventuels doublons de
libellés existants avant V6.

## Interface à valider avec B04

Le principal du conteneur doit exposer le sujet Keycloak (UUID) ou le nom
d’utilisateur et le rôle de realm `ADMIN`. L’application appelle l’[API
d’administration Keycloak](https://www.keycloak.org/docs-api/latest/rest-api/index.html)
du realm `municity` via un client confidentiel dédié au flux `client_credentials`.

| Variable du processus WildFly | Valeur attendue |
| --- | --- |
| `MUNICITY_KC_URL` | URL HTTPS du serveur sans slash final et sans le chemin du realm |
| `MUNICITY_KC_CLIENT_ID` | Identifiant du client technique |
| `MUNICITY_KC_CLIENT_SECRET` | Secret injecté au démarrage et conservé hors Git |

Prévoir la recherche, la lecture, la création et l’activation des utilisateurs
et la lecture et l’attribution des seuls rôles métier autorisés. Restreindre
les permissions côté Keycloak et tester les refus avec B04. Aucun droit de
gestion globale du realm n’est demandé. La démo isolée a utilisé les rôles
`manage-users`, `query-users` et `view-realm` de `realm-management`. Ces droits
de test doivent être revus avant usage partagé. La démo seule accepte
`http://keycloak:8080` avec `MUNICITY_KC_DEMO=true` sur son réseau Docker privé.
Laisser cette option absente en environnement partagé.

Si la configuration technique est absente, les opérations Keycloak renvoient
503. Les écrans du référentiel restent indépendants pour un ADMIN connecté.

## Vérifications

1. Démarrer Docker puis lancer `mvn -B -ntp clean verify` avec JDK 21.
2. Avec un compte de test ADMIN, créer un service et une démarche. Vérifier
   la deuxième publication et l’archivage dans le catalogue une fois F-02 intégré.
3. Rechercher un autre utilisateur fictif, attribuer `INSTRUCTEUR`, rechercher
   de nouveau ce compte puis retirer le rôle. Vérifier l’état après chaque action.
4. Vérifier les refus sur `/admin` sans identité (401), sans ADMIN (403) et
   sur un POST sans jeton CSRF valide (403).
5. Avec ADMIN, vérifier le refus 403 sous `/pieces/*` et `/api/v1/pieces/*`,
   même avec un autre rôle. À l’intégration A09, reprendre ce contrôle dans
   le service de lecture et vérifier chaque route réelle sur un fichier de test.

Après intégration de la liste des créneaux de A05, y filtrer les annexes
archivées. Le contrôle transactionnel lors de la réservation est déjà actif.
