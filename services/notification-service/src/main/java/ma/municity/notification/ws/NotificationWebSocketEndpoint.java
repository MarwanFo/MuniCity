package ma.municity.notification.ws;

import jakarta.json.Json;
import jakarta.websocket.CloseReason;
import jakarta.websocket.EndpointConfig;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnError;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.HandshakeRequest;
import jakarta.websocket.server.ServerEndpoint;
import jakarta.websocket.server.ServerEndpointConfig;
import ma.municity.notification.model.UserNotification;

import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Endpoint WebSocket authentifié (/ws/notifications) pour F-26.
 * Chaque session est liée au citizenId vérifié par la Gateway (X-Auth-Citizen-Id)
 * et ne reçoit jamais les notifications d'un autre citoyen.
 */
@ServerEndpoint(
        value = "/ws/notifications",
        configurator = NotificationWebSocketEndpoint.AuthConfigurator.class
)
public class NotificationWebSocketEndpoint {

    private static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final ConcurrentHashMap<String, Set<Session>> SESSIONS_BY_CITIZEN = new ConcurrentHashMap<>();

    public static class AuthConfigurator extends ServerEndpointConfig.Configurator {
        @Override
        public void modifyHandshake(ServerEndpointConfig sec, HandshakeRequest request,
                                    jakarta.websocket.HandshakeResponse response) {
            List<String> citizenHeaders = request.getHeaders().get("X-Auth-Citizen-Id");
            if (citizenHeaders != null && !citizenHeaders.isEmpty() && !citizenHeaders.get(0).isBlank()) {
                sec.getUserProperties().put("citizenId", citizenHeaders.get(0).trim());
            }
        }
    }

    @OnOpen
    public void onOpen(Session session, EndpointConfig config) {
        Object prop = config.getUserProperties().get("citizenId");
        String citizenId = prop != null ? prop.toString().trim() : "";
        if (citizenId.isBlank()) {
            try {
                session.close(new CloseReason(CloseReason.CloseCodes.VIOLATED_POLICY, "Authentification requise"));
            } catch (IOException ignored) {
            }
            return;
        }
        session.getUserProperties().put("citizenId", citizenId);
        SESSIONS_BY_CITIZEN.computeIfAbsent(citizenId, k -> ConcurrentHashMap.newKeySet()).add(session);
    }

    @OnClose
    public void onClose(Session session) {
        removeSession(session);
    }

    @OnError
    public void onError(Session session, Throwable error) {
        removeSession(session);
    }

    public static void pushToCitizen(UserNotification notification) {
        if (notification == null) return;
        Set<Session> targets = SESSIONS_BY_CITIZEN.get(notification.getCitizenId());
        if (targets == null || targets.isEmpty()) {
            return;
        }
        String payload = toJson(notification);
        for (Session session : targets) {
            if (session.isOpen()) {
                session.getAsyncRemote().sendText(payload);
            } else {
                targets.remove(session);
            }
        }
    }

    public static String toJson(UserNotification n) {
        return Json.createObjectBuilder()
                .add("id", n.getId().toString())
                .add("eventId", n.getEventId().toString())
                .add("eventType", n.getEventType())
                .add("subject", n.getSubject())
                .add("body", n.getBodyText())
                .add("read", n.isRead())
                .add("createdAt", TIME_FMT.format(n.getCreatedAt().atZoneSameInstant(CASABLANCA)))
                .build()
                .toString();
    }

    static void clearForTest() {
        SESSIONS_BY_CITIZEN.clear();
    }

    static int activeSessionsCount(String citizenId) {
        Set<Session> set = SESSIONS_BY_CITIZEN.get(citizenId);
        return set == null ? 0 : set.size();
    }

    private static void removeSession(Session session) {
        Object prop = session.getUserProperties().get("citizenId");
        if (prop != null) {
            Set<Session> set = SESSIONS_BY_CITIZEN.get(prop.toString());
            if (set != null) {
                set.remove(session);
            }
        }
    }
}

