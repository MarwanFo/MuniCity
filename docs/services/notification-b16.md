# Temps réel, SMS simulé et historique des notifications · B16 (F-26, F-27)

## 1. Canaux temps réel et SMS

- **SMS simulé (`SimulatedSmsSender`)** : journalise l’envoi structuré avec `citizenId` et `correlationId` sans exposer de donnée personnelle.
- **WebSocket authentifié (`/ws/notifications`)** : `NotificationWebSocketEndpoint` associe chaque session au `citizenId` vérifié par la Gateway (`X-Auth-Citizen-Id`). Les connexions non authentifiées sont fermées (`VIOLATED_POLICY`). Une notification destinée à `cit-42` n’est envoyée qu’aux sessions de `cit-42`.

## 2. Historique paginé et état lu/non lu (F-27)

- `GET /api/v1/notifications?page=0&size=10` : historique paginé de l’utilisateur connecté avec `unreadCount` et `totalItems`.
- `POST /api/v1/notifications/{id}/read` : marque la notification comme lue (refuse `403` pour tout autre utilisateur).

## 3. Intégration dans la page hôte de Marwan (A16 / S7)

Inclure les deux ressources servies par `notification-service` derrière la Gateway :

```html
<link rel="stylesheet" href="/api/v1/notifications/ui/notifications-widget.css">
<div id="municity-notifications-slot"></div>
<script src="/api/v1/notifications/ui/notifications-widget.js" defer></script>
<script>
  document.addEventListener('DOMContentLoaded', () => {
    window.MuniCityNotifications.mount(document.getElementById('municity-notifications-slot'), {
      apiBase: '/api/v1/notifications',
      wsUrl: '/ws/notifications'
    });
  });
</script>
```

Le style est strictement isolé sous `.mc-notifications` (aucun sélecteur global), conforme à `DESIGN_SYSTEM.md`, avec zone `aria-live="polite"` et rendu par `textContent` (aucun HTML brut depuis WebSocket).

## 4. Vérification

```powershell
mvn -f services/notification-service/pom.xml -B -ntp clean verify
```

