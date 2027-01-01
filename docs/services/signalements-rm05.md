# Alertes des signalements urgents (RM-05)

`report-service` classe un signalement urgent dès qu'il contient un danger connu ou que cinq citoyens distincts signalent le même lieu (rayon de 50 m) sur 24 h. L'identifiant est inscrit dans `report_alert` dans la même transaction que la priorité. Deux tâches indépendantes traitent cette ligne : envoi de courriels au responsable de la voirie et au technicien d'astreinte, puis publication persistante sur le topic Artemis `municity.report-alerts`. Les colonnes `sent_at` et `published_at` permettent de reprendre chaque livraison après une panne.

Le cœur ouvre un abonnement JMS durable et transmet les identifiants reçus aux sessions WebSocket `/municity/ws/signalements`. Le WebSocket exige une session de portail ayant ouvert l'écran agent et le jeton CSRF de cette session. Le message ne contient que l'identifiant du signalement ; l'écran recharge ensuite la liste filtrée par l'API autorisée. L'interface conserve son rafraîchissement périodique si la connexion WebSocket est interrompue.

Le délai nominal des tâches est de deux secondes. Le courrier et l'alerte WebSocket nécessitent respectivement MailHog et Artemis opérationnels. Après démarrage du cœur, son abonnement durable conserve les messages publiés pendant ses redémarrages.
