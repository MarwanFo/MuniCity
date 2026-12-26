# Revue technique du cœur MuniCity — A18 (#42)

## Périmètre

La base de travail est develop à 8ad8b76. Pour tester le cœur de façon autonome, cette branche reprend les migrations V3 à V10 des travaux A06 à A10, le profil et le catalogue de F-01 et F-02, ainsi que le filtre HTTP de A08 enrichi de mesures. Conserver une seule copie des migrations lors de l’intégration, sans changer leurs sommes de contrôle.

| Exigence | Implémentation | Vérification |
| --- | --- | --- |
| 15 entités concrètes | Annexe, Citoyen, Foyer, Creneau, RendezVous, ServiceMunicipal, Demarche, TypePiece, Demande, Agent, PieceJustificative, Affectation, Delegation, EvenementSortant et DerogationCompletude | RevueTechniqueIT valide le schéma PostgreSQL avec Hibernate |
| Héritage | Intervention abstraite, Affectation et Delegation en TABLE_PER_CLASS | Décompte polymorphe des interventions du tableau |
| Relations | Citoyen et Foyer en 1–1, Demande et pièces en 1–N, TypePiece et démarches en N–N | La navigation inverse ne doit pas écrire dans exigence_piece. Seule la collection ExigencePiece porte le champ obligatoire |
| Cycle de vie | Date de création de Demande via @PrePersist, @Version sur les données modifiables, ExigencePiece @Embeddable | Persistance et relecture de la date, vérification des jointures et RM07Test |
| Requêtes nommées | Demarche.publiees, Demande.parStatut, RendezVous.actifsParCreneau | Catalogue, agrégats et concurrence sur les créneaux |
| EJB | CacheMunicipal @Singleton @Startup après DonneesDemo, lectures concurrentes et actualisation exclusive | Actualisation appelle le proxy @Asynchronous chaque minute. Le chargement initial utilise REQUIRED et le rafraîchissement REQUIRES_NEW |
| API | [OpenAPI](../../src/main/webapp/openapi.yaml), DTO et ErreursApi | Tester les réponses ci-dessous. Les autorisations reposent sur le principal du conteneur |
| Observabilité | DatabaseReadiness, JournalHttp, MesuresHttp | JournalMesuresTest contrôle la corrélation, le rejet des identifiants invalides, les erreurs et l’exclusion du scrape |

## Reproduire sur une base de démonstration isolée

1. Avec JDK 21 et Docker, lancer `mvn -B -ntp clean verify`. Le test RevueTechniqueIT vérifie le cache vide, charge deux fois le même jeu puis contrôle les effectifs.
2. Configurer la datasource habituelle de WildFly sur une base vide dédiée. Ajouter `MUNICITY_DEMO=true` **au processus serveur** avant de déployer le WAR. Sans cette variable, seules les migrations sont appliquées. Ne pas activer ce mode en production.
3. Redémarrer avec la même base et vérifier les effectifs SQL. Le verrou de transaction sérialise les chargements concurrents. Les UUID fixes permettent de conserver les modifications des lignes existantes. Désactiver la variable ne supprime aucune ligne.
4. Avec un compte JDBC restreint, exécuter le jeu de démonstration avec le compte de préparation dans une transaction avant le premier déploiement, puis laisser la variable désactivée. Le cache requiert la lecture des tables agrégées.

```sql
SELECT (SELECT count(*) FROM annexe) AS annexes,
       (SELECT count(*) FROM demarche) AS demarches,
       (SELECT count(*) FROM citoyen) AS citoyens,
       (SELECT count(*) FROM demande) AS demandes;
-- Sur la base de démonstration vide, puis après redémarrage : 3 | 20 | 300 | 150
```

Les identifiants demo-a18-* sont fictifs. Ils ne créent aucun compte Keycloak. Les comptes par rôle et les 50 signalements de D-11 relèvent de l’intégration commune.

## Contrôles HTTP

Pour un contexte local /municity, exécuter dans PowerShell avec curl.exe.

```powershell
$base = "http://localhost:8080/municity"
curl.exe -i -H "X-Correlation-ID: demo-a18" "$base/api/v1/demarches"
curl.exe -i "$base/api/v1/admin/tableau"
curl.exe -fsS "$base/openapi.yaml"
curl.exe -fsS "$base/metrics"
```

Le premier appel retourne les démarches actives et renvoie demo-a18 en en-tête. Le tableau retourne 401 sans identité, 403 sans rôle ADMIN et 200 pour ADMIN après authentification du conteneur. Le cache décrit le dernier chargement réussi. Il ne doit pas servir à autoriser une opération métier.

Réserver la collecte de /municity/metrics au réseau interne. Les compteurs Prometheus sont locaux à chaque instance et repartent à zéro au redémarrage. Utiliser `rate(municity_http_requests_total[5m])` pour le débit et le rapport des taux de `municity_http_duration_seconds_sum` et `municity_http_duration_seconds_count` pour la latence moyenne en secondes. Les erreurs sont ventilées par classe 4xx et 5xx. Le filtre écrit un message JSON sans paramètres de requête et reprend X-Correlation-ID.

## Résultats locaux avant publication

- JDK 21, Maven en mode hors ligne, `clean verify` réussi. 6 tests unitaires et 7 tests d’intégration, aucun ignoré. JaCoCo couvre 243 lignes sur 292 (83,2 %).
- PostgreSQL 16 et WildFly en conteneurs isolés. Deux démarrages sur la même base ont donné les mêmes quatre effectifs. Catalogue de 20 démarches et mesures accessibles aux deux démarrages.
- WAR initial sans identité, tableau en 401. Deuxième déploiement avec authentification BASIC dans une copie temporaire du WAR, tableau en 403 pour CITOYEN et 200 pour ADMIN avec 150 demandes déposées. Le serveur a renvoyé le même identifiant de corrélation pour ces appels.
- Fichier OpenAPI lu avec SnakeYAML, références internes résolues. La validation bout en bout avec la Gateway et Keycloak reste à faire.

## À contrôler après intégration

- Réconcilier web.xml et le filtre JournalHttp avec A08 et A17. Conserver un seul identifiant entre Gateway, journal, audit et JMS.
- Rejouer F-05 (Criteria et pagination), F-07 (Stateful), les minuteurs et RM-08 dans le WAR intégré. Vérifier les politiques Keycloak et les droits du compte SQL.
- Compléter le contrat commun avec les routes des autres PR. Raccorder Prometheus, Grafana et les métriques JMS au déploiement commun.
- Attendre la CI sur la PR et vérifier également les contrôles A12 après intégration, notamment SonarCloud, OWASP et Trivy. Un build local seul ne valide pas cette étape.
