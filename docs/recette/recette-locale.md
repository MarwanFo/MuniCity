# Recette fonctionnelle locale du 25 décembre 2026

Branche `codex/integration-municity`, base `174f541` avec les correctifs locaux de recette. Windows, JDK 21, Docker Desktop et PostgreSQL. Les services ont été lancés par groupe pour limiter la RAM. Les comptes, paiements et messages de recette sont isolés dans le projet Compose `municity-recette`.

## Résultats observés

| Parcours | Résultat |
| --- | --- |
| Connexion et droits | Connexion Keycloak avec les deux citoyens, instructeur, responsable, guichet, régisseur et administrateur. API anonyme 401. Consultation fiscale d'un tiers 403. |
| Dépôt et instruction | Six étapes du dépôt gratuit, numéro créé, accès instructeur 403 avant prise en charge puis 200, proposition, rattachement, signature, délivrance et téléchargement PDF. Consultation par un autre citoyen 403. |
| Vérification et audit | Sur DEMO-1, code de vérification valide 200, code inconnu 404. Audit, CSV et tableau de bord accessibles à l'administrateur. Audit citoyen 403. |
| Rendez-vous | Deux sessions HTTP concurrentes sur la dernière place, une confirmation 200 après redirection et un conflit 409. Formulaire sans jeton CSRF refusé avec 403. |
| Notifications | Un mail dans MailHog. Deux WebSockets ouverts via la gateway, seul le gagnant a reçu AppointmentBooked. Lecture par un tiers 403, lecture par le destinataire 200, compteur ramené à zéro. |
| Fiscalité | Chacun des deux citoyens voit son avis. L'avis de 464 MAD bloque l'éligibilité avant règlement. Le paiement génère un événement, le service fiscal confirme PAID, puis le compte de service du cœur obtient CLEAR. |
| Paiement | Deux demandes simultanées avec une même clé donnent 201 et 200, même identifiant. Deux clés différentes sur une référence donnent 201 et 409. Quittance PDF accessible au propriétaire, refus 403 pour un tiers. |
| Remboursement | 75 MAD encaissés, 20 remboursés, solde journalier de 55 MAD avant les scénarios suivants. Rejeu identique sans doublon. Montant modifié avec la même clé et dépassement du solde refusés avec 409. |
| Registre SOAP | Panne simulée, calcul différé 202 et paiement bloqué 409. Après reprise, recalcul automatique de 100 à 75 MAD. Consultation de l'exonération par un tiers refusée avec 403. |

Les six builds Maven `clean verify` ont réussi. Les derniers rapports Surefire et Failsafe comptent 179 tests du cœur, 7 de la gateway, 13 des notifications, 7 des paiements, 4 des taxes et 1 du registre. Total de 211, aucun échec, aucune erreur, aucun test ignoré. Les tests du cœur incluent RM-01, RM-02, RM-06, RM-07 et RM-08. RM-03 et RM-04 sont dans les modules paiement et taxes. JaCoCo indique 2 498 lignes couvertes sur 2 818 dans le cœur.

## Contrôles de sécurité après la recette

| Contrôle local | Périmètre et résultat |
| --- | --- |
| Gitleaks | Historique de la branche et modifications préparées. Aucun secret détecté. |
| OWASP Dependency-Check 13.1.0 | Six rapports Maven sans vulnérabilité signalée. Base locale, mises à jour en ligne désactivées, sans OSS Index. Seuil de la CI conservé à 9. |
| Trivy 0.77.0 | Six images applicatives construites localement, analyses des paquets système et Java. Aucune alerte HIGH ou CRITICAL avec les bases du 25 décembre. Les images d'infrastructure tierces ne font pas partie de ce contrôle. |

La gateway, les taxes et les paiements utilisent Spring Boot 4.2.1 et Spring Cloud 2026.0.1. La documentation fiscale conserve son URL et affiche les opérations OpenAPI en lecture seule. Pour exécuter les requêtes, importer la spécification dans Postman. Le changement retire le paquet Swagger UI qui embarquait une version vulnérable de DOMPurify ([avis GHSA-hrxw-jjj6-2g2j](https://github.com/advisories/GHSA-hrxw-jjj6-2g2j)).

Le démarrage complet a été vérifié sur les images finales du commit `9206c0e` avec les volumes de recette existants. Les 17 services persistants étaient sains et les tâches init et seed ont terminé avec le code 0. Le portail a permis de déposer, instruire, signer et délivrer un nouveau dossier. Le citoyen a téléchargé le document MC-2026-3 et le QR a permis de vérifier son numéro sur la page publique. Le second citoyen a reçu 403 pour ce PDF. L’historique de paiements s’est actualisé pour les deux comptes. Chrome et Edge ont ensuite soumis la dernière place d’un même créneau et obtenu respectivement 303 et 409. La pile a été arrêtée à la fin de la recette.

## Rejouer les parcours

Sur une base locale de démonstration initialisée, ouvrir le [portail](http://127.0.0.1:8090/municity/) avec des sessions distinctes. Les opérations modifient les données du projet Compose sélectionné.

1. Avec `citoyen.demo`, déposer une demande gratuite à l'annexe Centre et noter le numéro.
2. Avec `instructeur.demo`, prendre la demande et proposer un accord. Avec `responsable.demo`, rattacher la demande puis signer. Avec `guichet.demo`, délivrer le document. Vérifier le PDF dans l'historique du citoyen et tester le code de vérification.
3. Avec `citoyen.demo` et `citoyen2.demo`, afficher le même créneau de capacité un dans deux sessions avant de valider. Vérifier le conflit, la notification du gagnant et [MailHog](http://127.0.0.1:8025/).
4. Avec le rôle régisseur, appeler `POST /api/v1/payments/exemptions/calculate` pour une nouvelle référence, le foyer `foy-10` et 100 MAD. Arrêter le simulateur avant le calcul pour reproduire le mode différé, puis le redémarrer. Vérifier le résultat via `GET /api/v1/payments/exemptions/{referenceId}` avec le compte propriétaire.

### Rejeu automatisé du règlement fiscal

Node.js 24, Docker Desktop et PowerShell, à la racine du dépôt. Le scénario encaisse réellement l'avis de test dans la base isolée. Sur le poste testé, il est déjà soldé. Pour le rejouer, utiliser un environnement de recette neuf contenant l'avis impayé. Le script s'arrête si l'avis est déjà soldé. Ne pas supprimer les volumes du projet principal.

```powershell
$env:COMPOSE_PROJECT_NAME = 'municity-recette'
try {
    docker compose up -d --build --wait keycloak payment-service tax-service
    docker compose up -d --build --no-deps --wait gateway
    Get-Content infra/demo/seed-taxes.sql,infra/local/identites.sql -Raw |
        docker compose exec -T postgres-taxes psql -1 -v ON_ERROR_STOP=1 -U municity_tax -d municity_taxes
    node infra/local/recette-fiscale.mjs
} finally {
    docker compose stop
    Remove-Item Env:COMPOSE_PROJECT_NAME
}
```

Le script vérifie les droits, l'éligibilité avant et après règlement, le montant, le numéro de quittance, le rejeu et le refus du double encaissement par UUID ou référence. Il ne journalise aucun secret.

## Vérifications complémentaires sur la version corrigée

### Signature commerciale

Dans la base de recette, le classement commercial de DEMO-D1 a été activé temporairement, puis rétabli. L'avis de test AVIS-REC-2024 du premier citoyen présentait 200 MAD d'impayés de plus de douze mois. Le responsable a obtenu un refus 409 sur le dossier instruit. Après le règlement de 200 MAD, la confirmation fiscale a pris environ 25 secondes. Le même dossier a ensuite reçu une décision ACCORD et le statut ACCORDEE. Le libellé initial de la démarche de test est resté inchangé.

### Historique des paiements

À chaque ouverture de l'historique, le cœur utilise son compte de service et l'identité du citoyen connecté pour demander ses paiements. Sur cinq opérations, quatre étaient visibles par le premier citoyen et une par le second. Le paiement de 200 MAD et sa quittance étaient présents une seule fois après deux consultations. Un remboursement intégral de 75 MAD a fait passer une autre ligne à REFUNDED et retiré la quittance. Un appel pour le compte d'un tiers a reçu 403. Service de paiement arrêté, les lignes déjà synchronisées restaient visibles avec un message d'indisponibilité.

Le remplacement du conteneur de paiement a révélé une adresse IP conservée en cache par la gateway. Après limitation du cache DNS à cinq secondes, le même appel a réussi avant et après changement d'adresse, sans redémarrage de la gateway.

### Navigateurs et vérification publique

Chrome et Edge en mode sans fenêtre, avec deux profils isolés sur le même poste, ont soumis la dernière place du créneau de 09 h. Edge a obtenu une confirmation après redirection 303. Chrome a affiché le conflit 409 et proposé un autre créneau. Les deux captures ont été contrôlées visuellement.

Deux PDF téléchargés depuis le portail ont été rendus à deux résolutions. Les quatre décodages du QR ont mené à une page publique HTTP 200 sans session. Les numéros MC-2026-1 et MC-2026-2 concordaient avec les documents.

### Limites

La lecture par caméra physique et l'essai sur deux postes ne sont pas couverts. Les liens générés localement utilisent 127.0.0.1, qui désigne le téléphone lui-même lors d'un scan mobile. Pour une démonstration mobile, configurer MUNICITY_PUBLIC_URL avec une URL HTTPS accessible depuis le téléphone avant de générer le document. La recette locale ne couvre ni la CI distante ni le déploiement GHCR.
