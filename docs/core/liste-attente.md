# F-09 · Liste d’attente du guichet

## Démonstration RM-01

Avec Docker actif, Java 21 et Maven, lancer depuis la racine du projet.

```sh
mvn -B -ntp -Dit.test=RM01Test verify
mvn -B -ntp clean verify
```

Les tests démarrent PostgreSQL 16 dans un conteneur temporaire et utilisent une horloge fixe. Le test JMS démarre Artemis en mémoire. Les résultats figurent dans `target/failsafe-reports/ma.municity.service.RM01Test.txt`.

1. Amal réserve la seule place du 8 octobre 2030 à 08 h UTC. Chaima puis Bilal demandent une place à la même annexe. Une seconde inscription dans cette file est refusée.
2. Le 6 octobre à 07 h 59 min 59 s, Amal peut encore confirmer. À 08 h, sans confirmation, sa réservation est annulée. Chaima reçoit une offre jusqu’à 20 h, heure exclue.
3. À 20 h, si Chaima n'a pas confirmé, la place passe à Bilal. Lui seul peut accepter. Une seconde confirmation ne publie aucun message supplémentaire.

## Décisions et intégration

- Le contrôleur doit fournir à `inscrire(sujet, creneau)` et `confirmer(sujet, rendezVous)` le sujet Keycloak authentifié. Les méthodes s’utilisent côté serveur. L’écran de réservation A05 et la connexion A08 ne sont pas encore intégrés à cette branche.
- Une inscription sur un créneau complet donne accès à la file de son annexe. Le rang croissant départage les inscriptions. Les titulaires d'une place active pour ce créneau sont ignorés.
- Le minuteur vérifie les échéances chaque minute, par lots de 100. Une transaction JTA par place verrouille le créneau et la réservation. Les index uniques V2 protègent la place offerte. La confirmation vérifie aussi l'heure sous verrou, même entre deux passages du minuteur.
- Hypothèses à valider avec le binôme. Une réservation directe effectuée après H−48 peut être confirmée jusqu'au début. Les offres sont limitées à 12 heures à compter du traitement et expirent au plus tard au début du créneau. Une offre expirée consomme le rang.
- Les événements sont enregistrés dans la même transaction que la modification. Le relais A06 les publie sur `municity.events` quand `MUNICITY_JMS_URL`, `MUNICITY_JMS_USER` et `MUNICITY_JMS_PASSWORD` sont configurés. Le consommateur B05 doit reconnaître [AppointmentOffered](../contracts/examples/appointment-offered.json) et dédupliquer par eventId. Seule l'acceptation d'une offre déclenche AppointmentBooked.
- Les migrations V3 et le relais sont repris à l'identique de #55. Pour les essais isolés avec V12, utiliser une base vierge dédiée. Lors de l’intégration, appliquer V4 à V11 avant V12 sur la base commune. Ne pas réutiliser la base isolée pour les autres branches.
