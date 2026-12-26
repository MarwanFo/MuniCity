# Recette commune et préparation de la livraison

Cette fiche organise la validation du binôme selon le cahier des charges et la répartition A/B. Reporter les résultats observés, la date, le commit, les postes et les liens des preuves. Une case cochée indique un contrôle effectivement réalisé sur la version identifiée.

## Périmètre et état initial

Le cahier des charges, section 10, prévoit pour deux étudiants le cœur, les notifications, les taxes, les paiements avec SOAP, la Gateway et la CI complète. Les signalements et le guichet virtuel sont exclus du périmètre à deux. Confirmer avec l'enseignant toute autre exclusion et conserver sa réponse.

Au départ de cette branche, develop est au commit `8ad8b76`. Les PR #54 à #74 sont ouvertes. Les fonctionnalités qu'elles contiennent nécessitent une intégration et une nouvelle vérification ensemble. La présente fiche ne constitue pas une validation finale.

### Vérification initiale du cœur

Le 21 décembre 2026, `mvn -o -B -ntp clean verify` a réussi sur le poste de Marwan avec JDK 21 et Docker. Les 2 tests unitaires et 6 tests d'intégration ont réussi, dont les 5 tests RM07Test. JaCoCo indique 71 lignes couvertes sur 72 pour ce socle. Ce résultat porte sur le commit initial de develop, pas sur l'application intégrée.

Le commit initial ne contient ni fichier Compose ni `.env.example`. Le démarrage complet et les autres règles restent à exécuter après intégration.

## Fiche d'exécution

| Information | Valeur |
| --- | --- |
| Date et personnes | À renseigner |
| Commit intégré et branche | À renseigner |
| Version du tag et SHA | À renseigner après livraison |
| Poste Marwan, OS et outils | À renseigner |
| Poste Chaymae, OS et outils | À renseigner |
| Lien CI et rapports | À renseigner |
| Anomalies et décisions | À renseigner avec liens d'issues |

## Intégration et démarrage

- [ ] Relire les contrats, les PR et leurs dépendances. Vérifier l'approbation d'un autre membre et les contrôles CI avant chaque fusion autorisée.
- [ ] Réconcilier les conflits et les migrations Flyway, préserver les contrôles de sécurité, l'audit, les données et les événements. Exécuter les tests du système intégré.
- [ ] Sur chaque poste vierge équipé de Docker, copier `.env.example` en `.env`, configurer les valeurs de démonstration documentées puis lancer `docker compose up -d`. Consigner les versions, les commandes et les résultats. Vérifier les healthchecks, volumes et redémarrage.
- [ ] Vérifier les comptes de chaque rôle, les URL du README, Keycloak, la Gateway, les bases séparées, Artemis et le registre SOAP. Ne conserver aucun mot de passe dans les preuves.
- [ ] Après publication de la version validée, tester le Compose de production avec les images GHCR du tag sur les deux postes. Consigner les SHA des images.

## Scénarios métier et preuves

| Contrôle | Preuve attendue sur la version intégrée | Résultat / lien |
| --- | --- | --- |
| RM-01 | RM01Test, limite H−48, offre 12 h, ordre de file et rejeu | À faire |
| RM-02 | RM02Test, pièce absente ou expirée, dérogation motivée et alerte | À faire |
| RM-03 | RM03Test et scénario fiscal selon le cahier des charges | À faire avec Chaymae |
| RM-04 | RM04Test et paiement ou registre SOAP selon le cahier des charges | À faire avec Chaymae |
| RM-06 | RM06Test, plafonds et suspension aux dates limites | À faire |
| RM-07 | RM07Test, dernière place et prise du même dossier en concurrence, succès unique et message de conflit. Démonstration à deux navigateurs | À faire ensemble |
| RM-08 | RM08Test, lectures et modifications de dossier, pièce et document, refus tracés, impossibilité de modifier le journal comme ADMIN | À faire |

Pour chaque scénario, conserver le rapport de test et un cas d'échec. Vérifier les droits sur les données d'autrui, les formulaires CSRF, l'upload, les documents PDF et la vérification QR. Rejouer les échanges de paiement, éligibilité, notifications et reprise après panne. Si un scénario échoue, créer ou lier une issue, corriger puis le rejouer.

## Qualité, sécurité et exploitation

- [ ] `mvn clean verify` et tests de tous les modules, JUnit 5, Mockito et intégration. Conserver les rapports et démontrer une couverture JaCoCo du cœur d'au moins 60 %.
- [ ] Vérifier le quality gate SonarCloud, le scan OWASP Dependency-Check et Trivy sur les images. Conserver les rapports, examiner les vulnérabilités critiques et leurs éventuelles justifications.
- [ ] Vérifier la protection des branches, les reviews, le suivi des issues et les preuves par tâche. Contrôler l'absence de secrets dans les fichiers et l'historique du dépôt.
- [ ] Vérifier HTTPS et cookies, la limitation de débit, les rôles, le stockage privé et les refus d'accès. Contrôler la santé et les métriques des services, le tableau de bord et la propagation de l'identifiant de corrélation.
- [ ] Vérifier la documentation OpenAPI de chaque service, le WSDL SOAP et la collection Postman avec des requêtes exécutées.

## Rapport, vidéo et transfert

- [ ] Assembler le rapport PDF de 15 à 25 pages. Inclure cas d'utilisation, classes, séquences RM-01 et RM-03, déploiement, choix techniques, sécurité, CI/CD, difficultés, déclaration des outils IA et bilan individuel d'une demi-page par membre.
- [ ] Relire la partie de l'autre. Reproduire et expliquer une modification de l'autre bloc. Pour RM-07, faire la démonstration à deux navigateurs.
- [ ] Enregistrer une vidéo de cinq minutes maximum. Marwan montre réservation, conflit et décision. Chaymae montre notification, exonération et panne SOAP. Ajouter le lien accessible au README avant le tag.
- [ ] Vérifier que chaque issue terminée porte le lien de PR, la preuve de test, un cas d'échec et les étapes de démonstration.

## Validation et livraison

- [ ] Chaymae et Marwan valident les résultats et les anomalies restantes. Consigner leurs validations et les liens.
- [ ] Préparer la PR de `develop` vers `main` avec version, notes et preuves. Obtenir l'approbation et la CI verte avant sa fusion.
- [ ] Après autorisation et fusion, créer le tag `v1.0.0` sur le commit validé et vérifier le workflow de publication GHCR ainsi que les images versionnées.
- [ ] Depuis le tag, lancer et exécuter la démonstration complète sur les deux postes. Joindre les résultats, les liens des images et le commit effectivement livré.

La validation sur les deux postes et le tag dépendent du travail intégré et de la participation de Chaymae.
