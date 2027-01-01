package ma.municity.security;

import jakarta.servlet.http.HttpSession;
import jakarta.websocket.CloseReason;
import jakarta.websocket.EndpointConfig;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnError;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.HandshakeRequest;
import jakarta.websocket.server.ServerEndpoint;
import jakarta.websocket.server.ServerEndpointConfig;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@ServerEndpoint(value = "/ws/signalements", configurator = SignalementsWebSocket.Auth.class)
public class SignalementsWebSocket {
    private static final Map<Session, HttpSession> SESSIONS = new ConcurrentHashMap<>();

    public static class Auth extends ServerEndpointConfig.Configurator {
        @Override public void modifyHandshake(ServerEndpointConfig config, HandshakeRequest request,
                                                jakarta.websocket.HandshakeResponse response) {
            if (request.getHttpSession() instanceof HttpSession session) {
                String token = request.getParameterMap().getOrDefault("csrf", java.util.List.of()).stream()
                        .findFirst().orElse("");
                Object staff = session.getAttribute("signalements.staff");
                Object expected = session.getAttribute("portail.csrf");
                if (staff instanceof String
                        && expected instanceof String csrf && csrf.equals(token)) {
                    config.getUserProperties().put("staffSession", session);
                }
            }
        }
    }

    @OnOpen public void open(Session socket, EndpointConfig config) throws IOException {
        Object session = config.getUserProperties().get("staffSession");
        if (!(session instanceof HttpSession authorized)) {
            socket.close(new CloseReason(CloseReason.CloseCodes.VIOLATED_POLICY, "Accès refusé"));
            return;
        }
        SESSIONS.put(socket, authorized);
    }

    @OnClose public void close(Session socket) { SESSIONS.remove(socket); }
    @OnError public void error(Session socket, Throwable ignored) { SESSIONS.remove(socket); }

    static void alert(UUID reportId) {
        String payload = "{\"type\":\"urgent\",\"id\":\"" + reportId + "\"}";
        SESSIONS.forEach((socket, session) -> {
            try {
                if (!socket.isOpen() || session.getAttribute("signalements.staff") == null) {
                    SESSIONS.remove(socket);
                } else {
                    socket.getAsyncRemote().sendText(payload);
                }
            } catch (IllegalStateException invalidated) {
                SESSIONS.remove(socket);
            }
        });
    }
}
