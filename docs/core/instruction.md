# A14 · Instruction et quotas (#32)

## Parcours

La servlet `/municity/instruction` utilise le principal du conteneur, le rôle et le jeton de session `portail.csrf`. Le navigateur ne fournit jamais l’identité de l’instructeur. Les ressources communes du portail et les migrations V5, V7 et V9 sont reprises des branches du cœur pour tester indépendamment de leur fusion.

1. Un instructeur actif saisit une référence connue dans son annexe et son service. La page ne liste pas les dossiers des autres agents.
2. `InstructionService.prendre` verrouille la demande via JPA, relit l’affectation ouverte puis verrouille l’agent avant de compter sa charge. L’index unique V7 protège aussi la base. Le passage en instruction conserve la mention SOUS_RESERVE et utilise la colonne de version existante.
3. L’instructeur affecté consigne les avis reçus avec le code du service actif. Il peut soumettre une proposition motivée d’accord, de refus ou de complément. Aucun avis minimum n’est imposé. La proposition verrouille la saisie et laisse le dossier actif. La décision appartient à F-13.
4. Au guichet, l’agent renseigne l’UUID du rendez-vous confirmé et terminé dans son annexe. Une absence ne peut être enregistrée qu’une fois. Le calcul utilise la fin du créneau, même en cas de saisie tardive.

## Vérification

Avec Java 21 et Docker, exécuter `mvn -B -ntp clean verify`. Les tests RM06Test et RM07Test passent par Failsafe. Les données de démonstration restent sous `src/test/resources`.

Pour reproduire la concurrence sur un WildFly de test avec authentification configurée, utiliser une base jetable migrée, charger `fixtures/R__guichet.sql` puis `instruction/R__instruction.sql` une fois. Associer deux comptes INSTRUCTEUR aux sujets `sara` et `yassine` ou adapter les sujets de la fixture aux comptes. Ouvrir deux sessions séparées sur `/municity/instruction` et prendre `MC-1` simultanément. Attendre un succès avec redirection et un refus HTTP 409. Le gagnant peut enregistrer un avis du service `URB` puis proposer un accord. L’autre compte reçoit 403 sur cette saisie.

## Règles et intégration

- V15 compte DEPOSEE, EN_COURS, EN_INSTRUCTION, SOUS_RESERVE et EN_ATTENTE_COMPLEMENT. Le plafond de cinq demandes s’applique au dépôt et à la réouverture. Une réouverture revérifie aussi les quarante dossiers par instructeur si une affectation reste ouverte.
- Deux rendez-vous maximum avec début futur, réservés ou confirmés. Les annulations libèrent une place. Quatre absences dans six mois calendaires inclus déclenchent trois mois de suspension, fin exclue, en heure marocaine. Chaque nouvelle absence qualifiante renouvelle la période.
- Les réservations actuelles sont traitées comme des prises en ligne. Avant intégration, prévoir un canal distinct pour une éventuelle réservation physique. F-09 devra sauter les personnes inéligibles pour éviter le rejet d’une offre par V15. F-07 devra présenter le refus de quota au dépôt. Aligner les statuts et la reprise après complément avec F-13.
- Vérifier les rôles avec Keycloak A08 et le parcours complet une fois les branches réunies. Tester sur une base neuve pour appliquer les migrations intermédiaires dans l’ordre.
