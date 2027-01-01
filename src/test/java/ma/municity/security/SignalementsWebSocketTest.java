package ma.municity.security;

import jakarta.servlet.http.HttpSession;
import jakarta.websocket.EndpointConfig;
import jakarta.websocket.RemoteEndpoint;
import jakarta.websocket.Session;
import jakarta.websocket.server.HandshakeRequest;
import jakarta.websocket.server.ServerEndpointConfig;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SignalementsWebSocketTest {
    @Test
    void handshakeWithoutStaffSessionIsRejected() {
        HandshakeRequest request = mock(HandshakeRequest.class);
        ServerEndpointConfig config = mock(ServerEndpointConfig.class);
        Map<String, Object> properties = new HashMap<>();
        when(config.getUserProperties()).thenReturn(properties);
        new SignalementsWebSocket.Auth().modifyHandshake(config, request, null);
        assertTrue(properties.isEmpty());
    }

    @Test
    void onlyStaffSessionWithMatchingCsrfReceivesUrgentAlert() throws Exception {
        HttpSession staff = mock(HttpSession.class);
        when(staff.getAttribute("signalements.staff")).thenReturn("agent");
        when(staff.getAttribute("portail.csrf")).thenReturn("secret");
        HandshakeRequest request = mock(HandshakeRequest.class);
        when(request.getHttpSession()).thenReturn(staff);
        when(request.getParameterMap()).thenReturn(Map.of("csrf", List.of("secret")));
        ServerEndpointConfig config = mock(ServerEndpointConfig.class);
        Map<String, Object> properties = new HashMap<>();
        when(config.getUserProperties()).thenReturn(properties);
        new SignalementsWebSocket.Auth().modifyHandshake(config, request, null);
        assertSame(staff, properties.get("staffSession"));

        Session socket = mock(Session.class);
        RemoteEndpoint.Async remote = mock(RemoteEndpoint.Async.class);
        when(socket.isOpen()).thenReturn(true);
        when(socket.getAsyncRemote()).thenReturn(remote);
        SignalementsWebSocket endpoint = new SignalementsWebSocket();
        endpoint.open(socket, config);
        UUID reportId = UUID.randomUUID();
        SignalementsWebSocket.alert(reportId);
        verify(remote).sendText("{\"type\":\"urgent\",\"id\":\"" + reportId + "\"}");
        endpoint.close(socket);

        when(request.getParameterMap()).thenReturn(Map.of("csrf", List.of("wrong")));
        properties.clear();
        new SignalementsWebSocket.Auth().modifyHandshake(config, request, null);
        assertFalse(properties.containsKey("staffSession"));
        endpoint.open(socket, config);
        verify(socket).close(any());

        properties.put("staffSession", staff);
        endpoint.open(socket, config);
        when(socket.isOpen()).thenReturn(false);
        SignalementsWebSocket.alert(UUID.randomUUID());
        verifyNoMoreInteractions(remote);
        endpoint.error(socket, new IOException("closed"));
    }
}
