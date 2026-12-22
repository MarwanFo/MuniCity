# F-02 · Catalogue des démarches

La consultation est publique et en lecture seule. Le catalogue indique les **types** de pièces à préparer. Aucune pièce déposée par un citoyen ni donnée de foyer n'est exposée.

| Chemin | Résultat |
| --- | --- |
| `/municity/demarches` | Toutes les démarches publiées par des services actifs. |
| `/municity/demarches?service=URBANISME` | Exemple de filtre par code de service. |
| `/municity/demarches/TRAVAUX` | Exemple de fiche avec son service, le délai légal, les frais en MAD et les pièces. |

Les codes des deux exemples viennent du jeu de test. Une fiche non publiée, un service fermé ou un code inconnu renvoient 404. Une base vide donne un catalogue sans fiches.

## Référentiel

La migration V5 crée les tables `service`, `demarche`, `type_piece` et `exigence_piece`. Une seule révision peut être active par code. Pour publier une nouvelle révision, désactiver la précédente et activer la nouvelle dans la même transaction. L'URL reste stable. Les demandes futures devront référencer l'identifiant de leur révision.

`CatalogueService` lit les révisions publiées et leurs exigences dans PostgreSQL via le graphe JPA `Demarche.catalogue`. Le servlet reçoit des DTO détachés. Une fiche sans pièce reste visible. Le délai 0 s'affiche « Le jour même » et les frais nuls « Gratuit ». La gestion administrative du référentiel relève de F-33.

## Vérification locale

Depuis la racine du cœur, avec Java 21 et Docker, lancer `mvn -B -ntp clean verify`. Les tests `CatalogueIT` et `CatalogueServletTest` couvrent la publication, les révisions, la lecture des pièces, les filtres et les cas d'absence.

Pour une démonstration manuelle, employer une base isolée et démarrer WildFly avec `MUNICITY_CATALOGUE_DEMO=true` afin d'afficher « Données fictives ». Après les migrations, charger une seule fois le [jeu de test](../../src/test/resources/catalogue/R__catalogue.sql) dans cette base vide. La variable ne charge aucune donnée. Les exemples ne sont pas intégrés au WAR.

1. Vérifier les cinq fiches, puis filtrer sur Urbanisme. Il doit rester deux démarches.
2. Ouvrir « Autorisation de travaux ». Vérifier le délai de 15 jours, les frais de 150,50 MAD, les deux pièces obligatoires et la photographie facultative.
3. Revenir au catalogue et consulter le plan d'aménagement. Vérifier la gratuité, le délai le jour même et l'absence de pièces.
4. Vérifier que les codes `BROUILLON` et `RETRAIT` renvoient 404.

Sur la base partagée, intégrer les migrations V3 (A06) et V4 (F-01) avant V5. Les données de test ne constituent pas un barème officiel.
