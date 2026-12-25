# A10 · F-07 — Dépôt en six étapes

Le parcours se trouve sous `/municity/depot`. Se connecter comme citoyen et disposer
d’un profil actif. Une session garde un parcours en cours. À la déconnexion ou
à l’expiration de la session, la saisie non confirmée est perdue.

## Parcours

1. Choisir une démarche publiée et une annexe active. La révision du catalogue
   détermine les exigences, les frais et le délai.
2. Vérifier le nom et l’adresse électronique du citoyen. Le serveur retrouve le
   compte à partir du sujet de connexion. Le navigateur ne choisit pas le citoyen.
3. Décrire la demande en 2 000 caractères maximum. Le bouton Retour conserve
   le texte saisi. Les champs propres à la variante métier restent à préciser.
4. Joindre séparément les justificatifs PDF, JPG ou PNG de 10 Mio maximum chacun.
   Une pièce peut être retirée et remplacée. Un changement de démarche retire
   les pièces incompatibles. Les pièces obligatoires absentes ou périmées bloquent
   le parcours normal. Les dérogations et alertes JMS sont le ticket F-08.
5. Vérifier les frais du catalogue en MAD. Aucun paiement n'est déclenché ici.
6. Vérifier le récapitulatif puis confirmer. Le reçu indique le numéro du dossier
   et l’échéance. Une nouvelle demande est une action explicite.

## Fonctionnement

- `DepotServlet` valide le rôle, le jeton CSRF, les paramètres et les limites
  du formulaire. Les POST réussis redirigent vers un GET. Le rendu JSP échappe
  les données et propose le français et l’anglais.
- `ParcoursDepot` est un EJB Stateful de portée session. Il contrôle le sujet,
  l’identifiant et la version du parcours. Un formulaire obsolète provoque un
  conflit HTTP 409. Répéter la confirmation renvoie le reçu existant.
- `JustificatifEnAttente` conserve une référence vers un fichier temporaire
  privé, hors du WAR. Le serveur le supprime après retrait, abandon, confirmation
  ou destruction du bean. Un arrêt brutal peut nécessiter un nettoyage des
  fichiers temporaires. Prévoir un répertoire temporaire privé par instance.
- `DepotService.confirmer` relit le profil, le catalogue et les exigences dans
  une transaction distincte. Le dépôt utilise le même UUID que le parcours.
  L’unicité en base garantit un seul dossier et un seul jeu de pièces même
  avec deux transactions concurrentes. Un échec annule les écritures et le
  mécanisme de A09 nettoie les pièces finales.
- V9 ajoute les informations, la date de dépôt et l’échéance. Le calcul utilise
  les jours calendaires du catalogue à partir de la date locale de Casablanca.
  Les règles spécifiques de délai légal relèvent de F-12.

## Vérification locale

Avec Docker et le JDK 21, lancer `mvn -B -ntp clean verify`. Les tests de
`ParcoursDepotTest`, `DepotServletTest` et `DepotServiceIT` couvrent le retour,
les contrôles de session et le double envoi concurrent sur PostgreSQL.

Le développement part de develop. Les prérequis V4 à V8 et les utilitaires
de validation et de stockage sont repris sans modifier les branches sources.
Sur la base commune, appliquer les migrations dans l’ordre, y compris V3.
Le démarrage connecté nécessite A08 et un client OIDC configuré. Utiliser le
stockage privé `MUNICITY_PIECES_DIR` de A09. La démo isolée peut charger
`src/test/resources/acces/R__demandes.sql` puis
`src/test/resources/pieces/R__types_pieces.sql` sur une base migrée vide.

Pour reproduire le contrôle, remplir les trois premières étapes, revenir depuis
les pièces et vérifier le texte. Joindre une pièce fictive, confirmer puis
actualiser la page. Vérifier qu'un seul numéro a été généré pour le parcours.
Avec A08 et A09 intégrés, consulter le dossier dans `/demandes` et les pièces
dans `/pieces` avec le même compte.
