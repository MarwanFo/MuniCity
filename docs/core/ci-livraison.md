# A12 · Contrôles et livraison du cœur et des services

## Exécuter la CI

`ci.yml` démarre sur chaque pull request, sur les pushs vers `develop` et pendant une livraison. Le job **Cœur Jakarta EE** conserve son nom pour les règles de branche. GitHub conserve les rapports dans **Actions → CI → exécution → Artifacts → verification-core**. Une étape rouge interdit la livraison, même si les autres contrôles produisent des rapports.

Les scripts utilisent Python 3, JDK 21, Maven, Bash et Docker avec des conteneurs Linux. Depuis la racine du dépôt, utiliser les commandes suivantes dans un environnement de travail isolé.

```bash
python3 -B -m unittest discover -s .github/ci -v
python3 .github/ci/pipeline.py verify
python3 .github/ci/pipeline.py dependencies
python3 .github/ci/pipeline.py images
bash .github/ci/smoke.sh
```

Sous Windows, utiliser `py` pour Python et Git Bash pour le dernier script. Le premier téléchargement des bases de vulnérabilités peut prendre plusieurs minutes. Les archives locales restent dans `target/ci/images` jusqu'au prochain `clean`.

### Convention à vérifier ensemble avant le tag

| Contexte | Image prévue |
| --- | --- |
| Racine | `ghcr.io/marwanfo/municity-core` |
| `gateway/` | `ghcr.io/marwanfo/municity-gateway` |
| `services/notification-service/` | `ghcr.io/marwanfo/municity-notification-service` |
| `services/tax-service/` | `ghcr.io/marwanfo/municity-tax-service` |
| `services/<nom>/` | `ghcr.io/marwanfo/municity-<nom>` |

Le script découvre automatiquement les contextes directs qui contiennent un `pom.xml` ou un `Dockerfile`. Il demande les deux fichiers pour chaque application détectée. Les noms doivent être uniques et composés de lettres minuscules, chiffres et tirets. Un dossier encore absent ne produit aucune image. Comparer l'inventaire réel de B11 à ces chemins et au Compose de production avant de préparer v0.1.0. Les images tierces telles que PostgreSQL et Keycloak restent fournies par leurs éditeurs.

### Vérifications

L'image du cœur utilise la distribution [WildFly EE 10 41.0.1.Final](https://www.wildfly.org/downloads/) avec JDK 21. Le Dockerfile fixe aussi son digest. Lors d'une mise à jour, conserver la compatibilité Jakarta EE 10 et rejouer le scan de l'image finale et le démarrage avec et sans le profil OIDC.

1. Maven exécute `clean verify` dans chaque application. Chaque module doit exécuter un test d'intégration. Le pipeline lit les rapports Failsafe ou, pour les modules qui utilisent Surefire, vérifie explicitement le routage HTTP de la Gateway, le dialogue SMTP des notifications, la réponse SOAP du simulateur et l’émission annuelle des taxes. Le profil `oidc` du cœur est activé quand ses sources sont présentes. Le rapport JaCoCo du cœur doit exister et couvrir au moins 60 % des lignes. Si le test de contrats B02 existe, un conteneur Node isolé exécute le test sur une copie des contrats après installation des dépendances verrouillées.
2. La CI génère `target/ci/sonar.properties` à partir des répertoires de sources et des rapports disponibles. Elle envoie les résultats au projet SonarCloud configuré et attend le verdict du Quality Gate.
3. OWASP Dependency-Check examine les dépendances de chaque module Maven. Un score CVSS de 9 ou plus, une erreur d'analyse ou l'absence de l'un des deux rapports HTML et JSON bloque la CI. La base locale se trouve dans `~/.cache/municity/owasp`.
4. Le pipeline construit chaque image, vérifie que l'utilisateur déclaré est non root et enregistre l'archive Docker. Trivy analyse cette archive et renvoie une erreur pour toute vulnérabilité CRITICAL. Les rapports JSON se trouvent dans `target/ci/trivy-*.json`. Corriger les dépendances ou l'image de base puis rejouer le contrôle. Aucune exclusion globale n'est appliquée.
5. Le test de démarrage utilise un réseau Docker temporaire et une base PostgreSQL 16 vierge. Avec A08, il instancie également un realm Keycloak éphémère pour la découverte OIDC. Il vérifie la sonde WildFly et la page d'accueil. Les tests des parcours de connexion avec les comptes de l'équipe relèvent de l'environnement intégré.

### Configuration GitHub

Dans **Settings → Secrets and variables → Actions**, renseigner les paramètres suivants sur le dépôt. Les valeurs sensibles ne doivent pas figurer dans le dépôt, les commandes ou les captures.

| Paramètre | Type | Utilisation |
| --- | --- | --- |
| `SONAR_ORGANIZATION` | Variable | Clé de l'organisation SonarCloud |
| `SONAR_PROJECT_KEY` | Variable | Clé du projet relié au dépôt |
| `SONAR_TOKEN` | Secret | Analyse du projet et consultation du Quality Gate |
| `NVD_API_KEY` | Secret recommandé | Réduction des délais de mise à jour NVD pour Dependency-Check |
| `GITHUB_TOKEN` | Fourni par Actions | Droit `packages: write` limité au job de publication |

Configurer une analyse pilotée par la CI côté SonarCloud. Vérifier la branche de référence et le Quality Gate. Sans les trois paramètres SonarCloud, la CI signale explicitement le contrôle manquant. Les secrets ne sont pas transmis aux PR de forks non approuvées. Ne pas exécuter leur code avec un jeton privilégié.

### Vérifier le blocage et la livraison

- Les tests de la CI couvrent les seuils 59 % et 60 %, une intégration absente ou ignorée, les collisions de noms et les échecs simulés des scanners. Pour une preuve Maven, dans une copie jetable uniquement, relever temporairement le seuil au-dessus de la couverture observée et exécuter `mvn -B -ntp clean verify`. Conserver le message JaCoCo et le code de sortie non nul.
- Avant la livraison S4, réunir les modules validés, vérifier les contrôles sur GitHub, rapprocher les noms d'images du Compose B11, préparer les notes de version et faire approuver la PR de `develop` vers `main`.
- Après accord de l'équipe, le push d'un tag `v*` sur un commit de l'historique de `main` déclenche `release.yml`. Le workflow rejoue la CI. Le job de publication récupère les archives contrôlées du même run et publie chaque image avec deux références, la version complète comme `v0.1.0` et le SHA Git complet. Le résumé du run indique les références publiées.
- Sur chaque poste, utiliser `docker buildx imagetools inspect` pour comparer les digests des deux références de chaque image. Ils doivent coïncider. Puis démarrer le Compose de production avec `--no-build`, contrôler les sondes et consigner les résultats dans le ticket #23.

## Questions de soutenance

**Pourquoi contrôler les rapports après Maven ?** Un module peut terminer sans exécuter ses tests d'intégration. Le pipeline vérifie le nombre de tests réellement exécutés et exige un rapport JaCoCo exploitable pour le cœur.

**Pourquoi utiliser deux scanners ?** Dependency-Check examine les dépendances Maven du projet. Trivy examine les composants de l'image finale, y compris les bibliothèques fournies par WildFly et les paquets du système.

**Comment livrer l'image qui a passé le contrôle ?** La CI sauvegarde chaque image, scanne cette archive et la transmet au job GHCR. Ce job charge l'archive et applique les deux tags sans reconstruire l'image.
