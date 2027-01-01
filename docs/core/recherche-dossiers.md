# A11 · Recherche des demandes (F-05)

## Utiliser la recherche

Après connexion, ouvrir **Demandes** dans le portail ou accéder à `/municity/demandes`. La recherche porte sur les dossiers accessibles au compte connecté. Le formulaire envoie les critères en GET et revient à la première page. Les boutons de pagination conservent les valeurs du formulaire. **Effacer les filtres** recharge la liste initiale.

| Paramètre | Recherche |
| --- | --- |
| `numero` | Fragment du numéro de dossier |
| `nom` | Nom, prénom ou combinaison des deux dans les deux ordres |
| `demarche` | Fragment du code ou du libellé de la démarche du dossier |
| `statut` | Code exact, par exemple `EN_COURS` ou `DEPOSEE` |
| `annexe` | Fragment du code ou du nom |
| `date` | Jour de création du dossier au format AAAA-MM-JJ dans le fuseau Africa/Casablanca |
| `page` | Entier positif à partir de 1. Une page au-delà de la dernière revient à la dernière page disponible. |

Les critères se cumulent. Les recherches de texte ignorent la casse et interprètent les caractères % et _ littéralement. La date inclut le début du jour et exclut le début du lendemain. Les URL de recherche peuvent contenir un nom. Utiliser des données fictives pour les captures et les liens de démonstration.

## Périmètre et pagination

La servlet traite les chemins exacts `/demandes` et `/demandes/`. Avec A08, les liens **Consulter** ouvrent les fiches sécurisées `/demandes/{numero}`. La route JSON d'A08 conserve son contrat.

La vue `dossier_recherche` présente une ligne par demande. L'EJB construit deux requêtes JPA Criteria avec les mêmes restrictions pour le total et la page. La base trie par date de création décroissante, puis par numéro unique croissant. La taille est de dix dossiers. L'ordre est déterministe pour un jeu de données inchangé. De nouveaux dépôts entre deux lectures peuvent déplacer des lignes.

- Un citoyen voit ses dossiers. Un agent de guichet actif voit ceux de son annexe.
- Un responsable actif doit être désigné sur le dossier et appartenir au service et à l'annexe.
- Un instructeur actif du service et de l'annexe doit avoir une affectation en cours ou une délégation valide. La sous-requête d'appartenance à `instruction_autorisee` évite les doublons quand les deux s'appliquent.
- Un régisseur du service et de l'annexe ne reçoit que le numéro et les frais. Les filtres sur d'autres champs renvoient 403 pour empêcher de déduire des informations par le comptage.
- Sans session, le serveur répond 401. Un rôle non autorisé seul donne 403. Une date invalide, une page non positive ou un filtre trop long donne 400.

## Tests reproductibles

Avec JDK 21, Maven et Docker démarré, lancer depuis la racine du cœur

```powershell
mvn -B -ntp clean verify "-Dit.test=RechercheDossiersIT"
mvn -B -ntp clean verify
```

Les tests utilisent PostgreSQL 16 via Testcontainers. Pour une démonstration avec l'authentification A08, assembler les branches du cœur sur une base de test neuve, activer le profil `-Poidc` et configurer Keycloak. Les migrations V5 et V7, le gabarit de portail et les ressources associées sont repris sans modification des prérequis en attente. V11 ajoute les vues et les index. Charger uniquement sur la base de démonstration les fichiers suivants dans cet ordre.

1. `src/test/resources/acces/R__demandes.sql`
2. `src/test/resources/recherche/R__recherche.sql`

Avec Amal, chercher `MC-2`. Le total est de 12. La première page contient MC-2001 à MC-2010 et la deuxième MC-2011 et MC-2012. La fiche MC-2000 de Bilal renvoie 403. Avec Bilal, le même filtre ne renvoie que MC-2000. Avec Sara, la recherche sans critère ne renvoie que MC-1001. Avec la régie, essayer `/municity/demandes?nom=Amal` pour vérifier le refus.
