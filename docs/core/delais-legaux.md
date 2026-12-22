# F-12 · Suivi des délais légaux

Après connexion sur le portail intégré A08, ouvrir `/municity/delais`. La branche F-12 seule renvoie 401 aux visiteurs anonymes. Utiliser le code d'une démarche (par exemple ACTE), cocher « En retard uniquement » ou combiner les deux. Les compteurs portent sur les résultats filtrés. Les dates sont au format AAAA-MM-JJ.

## Calcul

- Le dépôt du dossier et la date de consultation sont convertis avec les mêmes règles PostgreSQL pour Africa/Casablanca. Le jour du dépôt vaut J0. La durée est exprimée en jours calendaires, comme dans F-07.
- La date enregistrée prévaut, y compris après un report. Si elle manque, la vue V14 ajoute le délai de la révision liée au dossier à la date locale de dépôt. Le minuteur EJB persiste les valeurs manquantes toutes les quinze minutes. L'affichage fonctionne aussi avant son premier passage.
- Le jour de l'échéance, le dossier est encore dans les délais. À minuit le lendemain, le retard vaut un jour. Les dossiers les plus urgents apparaissent en tête. Les demandes sans date de dépôt et les dossiers clos ne sont pas comptés.

## Périmètre de lecture

Un agent actif du guichet voit son annexe. Un responsable voit les dossiers dont il est responsable dans son annexe et son service. Un instructeur du même périmètre doit être affecté ou disposer d'une délégation en cours. La vue V11 vérifie ces missions à l'heure de la base. Les comptes de régie et d'administration sont exclus de cet écran, même en cas de cumul. Les noms des citoyens et les pièces ne sont pas exposés.

## Démonstration

Avec Docker, Maven et Java 21, lancer `mvn -B -ntp clean verify`. Les données de test sont chargées uniquement dans PostgreSQL temporaire. Consulter les rapports de DelaisServletTest et SuiviDelaisIT sous target.

| Dossier | Date de dépôt au Maroc | Délai | Date limite | Au 5 octobre 2025 |
| --- | --- | --- | --- | --- |
| MC-1001 · ACTE | 2 octobre 2025 | 1 jour | 3 octobre | 2 jours de retard |
| MC-1002 · PERMIS | 2 octobre 2025 | 5 jours | 7 octobre | 2 jours restants |

Le responsable voit deux dossiers et Sara uniquement MC-1001 sans délégation. Tester également `?lang=en&demarche=PERMIS` et `?retard=1`. Les exemples utilisent une horloge fixe. Sur le portail, le jour courant détermine le retard.

La branche reprend les migrations V5, V7, V9 et V11 et le gabarit du portail. Utiliser une base isolée pour les essais de cette branche. Appliquer les migrations antérieures avant V14 sur la base commune. Les rappels JMS relèvent de F-10.
