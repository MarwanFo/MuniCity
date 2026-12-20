# A09 — Dépôt et téléchargement des justificatifs

## Utilisation

Sur le cœur authentifié, ouvrir `/municity/pieces`, choisir une demande puis un
type de pièce prévu par sa démarche. Joindre un fichier, éventuellement indiquer
sa date de fin de validité et valider. La redirection après le dépôt permet de
rafraîchir la page sans envoyer à nouveau le formulaire. Le contrôle de la
complétude et des dates de validité à la soumission relève de A10.

| Route relative au contexte | Comportement |
| --- | --- |
| `GET /pieces` | Demandes accessibles selon les droits de A08 |
| `GET /pieces?demande=MC-1001` | Types attendus et pièces du dossier autorisé |
| `POST /pieces` | Formulaire multipart avec `csrf`, `demande`, `type` (UUID), `fichier` et `expiration` facultative |
| `GET /pieces/{uuid}` | Téléchargement avec disposition attachment et cache interdit |

Le dépôt est réservé au citoyen propriétaire. Les agents du guichet, les
instructeurs et les responsables peuvent lire les justificatifs des seules
demandes accessibles selon les règles de A08. Une affectation ou une délégation
est revérifiée à chaque téléchargement. ADMIN et REGISSEUR sont exclus même
en présence d'un autre rôle. Une référence absente et une référence interdite
renvoient toutes deux 403. Sans identité, les routes renvoient 401.

## Contrôle et conservation

- Maximum de 10 × 1 024 × 1 024 octets par fichier. L'enveloppe multipart a
  64 Kio de marge. La limite HTTP du serveur peut interrompre une requête
  qui dépasse toute l'enveloppe avant l'exécution du servlet.
- Les extensions PDF, JPG, JPEG et PNG doivent correspondre au type MIME et au
  contenu. [Apache PDFBox](https://pdfbox.apache.org/download.html) analyse le
  PDF en mode strict. Un PDF chiffré ou sans page est refusé. ImageIO lit les
  images via un décodage sous-échantillonné. Une limite de 100 millions de pixels
  protège le décodeur. Ces contrôles ne remplacent pas un antivirus.
- Le nom du fichier fourni par le navigateur n'est utilisé que pour le contrôle
  de l'extension. L'identifiant du téléchargement et la clé physique sont deux
  UUID distincts. PostgreSQL conserve les métadonnées uniquement. La pièce
  est téléchargée sous un nom générique.
- L'application supprime le fichier en cas d'échec d'écriture ou de transaction
  annulée. Un arrêt brutal du processus avant la fin du commit nécessite une
  vérification des fichiers orphelins par rapport à `cle_stockage` avant nettoyage.

## Déploiement du cœur

Définir `MUNICITY_PIECES_DIR` avec un chemin absolu vers un répertoire privé
existant, hors des déploiements et de toute racine servie par HTTP. L'image
prépare `/var/lib/municity/pieces` pour l'UID 1000, avec mode 0700.
Monter un volume persistant dédié à cet emplacement et sauvegarder les pièces
avec leurs métadonnées. Sur un système POSIX, les nouveaux fichiers ont le
mode 0600. Sans espace de stockage configuré, la lecture et l'écriture
échouent sans utiliser un dossier public de secours.

Cette branche reprend les migrations V5 et V7 et le contrôle des demandes de
A08 à l'identique. Intégrer V3 à V8 dans l'ordre sur la base commune.
La connexion OIDC nécessite A08 et le client B04. La branche seule ne crée
aucune identité. Les paramètres et le démarrage du profil sont documentés
dans le guide de sécurité de A08. Conserver la limite de la requête multipart
lors du raccordement à la passerelle.

## Validation sur des données fictives

1. Lancer Docker et `mvn -B -ntp clean verify` avec le JDK 21.
2. Pour une démo sur une base isolée migrée et vide, charger uniquement les
   scripts de test `acces/R__demandes.sql` puis `pieces/R__types_pieces.sql`
   depuis `src/test/resources`. Ils ne sont pas inclus dans le WAR.
3. Avec le citoyen de MC-1001, déposer un exemple sans données réelles,
   le télécharger et comparer les octets. Contrôler le refus 415 d'un PNG
   présenté comme PDF, le refus 413 à 10 Mio + 1 octet et le refus 403
   d'un formulaire sans jeton valable.
4. Ouvrir le lien du fichier avec le citoyen de MC-1002, un administrateur et
   un régisseur. Vérifier le refus 403. L'instructeur de MC-1001 doit pouvoir
   télécharger le fichier sans droit de dépôt sur cette demande.
5. Vérifier dans `PieceServiceIT` que l'annulation après insertion laisse le
   dossier de stockage vide et aucune ligne en base.
