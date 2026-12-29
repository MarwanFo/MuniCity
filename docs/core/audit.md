# A17 · Journal d’audit — F-34 et RM-08 (#41)

## Utilisation

Après authentification avec ADMIN, ouvrir `/municity/audit`. La page affiche les 50 dernières traces en ordre décroissant d’identifiant. Les filtres acteur, type et référence sont exacts. Les dates sont inclusives, selon Africa/Casablanca. La page suivante conserve les filtres. L’export `/municity/audit.csv` reprend tous les résultats filtrés par lots de 500, indépendamment de la page courante. Chaque ouverture ou demande d’export produit une trace. Le CSV UTF-8 utilise le point-virgule, double les guillemets et neutralise les formules de tableur.

Un ADMIN voit les références, les actions, l’identifiant du sujet, la date, l’adresse distante, le résultat et la corrélation. Aucun contenu de fichier, motif détaillé, jeton ou code QR ne doit passer dans les champs du journal. Les données d’audit et leurs exports doivent être réservés aux personnes habilitées. Derrière une passerelle, le conteneur doit résoudre l’adresse du client à partir de proxys de confiance. L’application utilise getRemoteAddr et ne fait pas confiance aux en-têtes fournis par le navigateur.

## Chemin d’une trace

1. Le filtre FiltreAudit passe avant SecuriteWeb pour couvrir aussi les refus avant appel métier. Le principal et l’IP sont liés à la requête. Le filtre HTTP de A08 reste distinct du journal métier.
2. Le descripteur WEB-INF/ejb-jar.xml lie IntercepteurAudit aux EJB. Seuls les services sensibles déclarés dans SERVICES sont traités. Le contexte SQL de la transaction utilise set_config avec portée locale. Le code extrait uniquement des références autorisées. Les lectures de listes conservent les références individuelles.
3. EcritureAudit utilise REQUIRES_NEW. Les refus et lectures déjà réalisés restent visibles même si le traitement appelant est annulé. Les déclencheurs V18 consignent les mutations de demande, piece_justificative et document_delivre dans la transaction qui les effectue. Une modification annulée ne produit donc pas de faux succès. Hors contexte EJB, la base utilise le compte de session et son adresse.
4. Les signatures et opérations de téléchargement déjà instrumentées par A15 et A16 conservent leurs traces métier. La fonction noter_expirations évite au minuteur de lire directement le journal. La contrainte unique V16 empêche une deuxième trace pour la même expiration.

## Séparation des comptes PostgreSQL

En développement, Flyway continue à migrer automatiquement. Le déclencheur sur journal_audit bloque UPDATE, DELETE et TRUNCATE même pour le propriétaire tant qu’il reste activé. Un propriétaire de schéma ou superutilisateur SQL peut changer les protections. Il ne doit jamais servir de compte applicatif en production.

Pour un déploiement avec séparation des privilèges, appliquer les migrations avec le compte de migration puis exécuter [audit-droits.sql](audit-droits.sql) avec le compte d’administration PostgreSQL. Attribuer le rôle municity_audit_app au compte JDBC non propriétaire, sans appartenance à un rôle plus puissant. Lui accorder séparément l’usage du schéma, la lecture de flyway_schema_history et les seuls droits métier nécessaires. Éviter les droits globaux sur toutes les tables. Configurer `MUNICITY_MIGRATIONS_EXTERNES=true` sur WildFly pour que le démarrage valide les migrations au lieu de les effectuer.

Le rôle peut insérer les colonnes métier du journal sans définir l’horodatage ou l’ID. Il n’a pas de SELECT direct. La fonction page_audit accède aux données avec les droits du propriétaire, par lots bornés. L’autorisation ADMIN de lecture est vérifiée par la servlet et l’EJB. Le compte JDBC peut appeler cette fonction et doit donc rester privé. L’interdiction de modification vise les comptes applicatifs, y compris le rôle métier ADMIN.

## Vérification

Avec JDK 21 et Docker, lancer `mvn -B -ntp clean verify`. RM08Test utilise PostgreSQL 16 et couvre permissions, refus persistants, lectures individuelles, mutations, annulation, filtres et pagination. AuditServletTest couvre les rôles, dates et export sur plusieurs lots.

Pour la démonstration, ouvrir un dossier autorisé puis tenter la même URL avec un second citoyen. Comparer dans le journal les entrées CONSULTER pour la même référence. Tenter une pièce avec ADMIN puis vérifier le refus, exporter les lignes filtrées et contrôler le CSV. Une requête d’un utilisateur sans rôle ADMIN sur /audit doit rendre 403.

La branche inclut les prérequis du cœur issus de A08, F-04 et A16 pour exercer les chemins réels indépendamment de leur fusion. Les tests utilisent des identités de démonstration. Après intégration, rejouer les parcours avec Keycloak et les services des autres branches, en particulier recherche, dépôt, complétude, instruction, délais et signatures. Conserver le filtre avant la sécurité, les trois familles de tests RM et la version du minuteur compatible avec le rôle restreint.
