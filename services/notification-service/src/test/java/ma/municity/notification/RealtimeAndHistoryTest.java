package ma.municity.notification;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.websocket.EndpointConfig;
import jakarta.websocket.RemoteEndpoint;
import jakarta.websocket.Session;
import ma.municity.notification.model.UserNotification;
import ma.municity.notification.service.NotificationHistoryService;
import ma.municity.notification.service.NotificationHistoryService.NotificationPage;
import ma.municity.notification.sms.SimulatedSmsSender;
import ma.municity.notification.ws.NotificationWebSocketEndpoint;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class RealtimeAndHistoryTest {

    @Test
    void deliversRealtimeMessageOnlyToRecipientSessionAndKeepsPaginatedHistory() throws Exception {
        // 1. Two open WebSocket sessions: cit-42 and cit-99
        Session session42 = mock(Session.class);
        RemoteEndpoint.Async remote42 = mock(RemoteEndpoint.Async.class);
        when(session42.isOpen()).thenReturn(true);
        when(session42.getAsyncRemote()).thenReturn(remote42);
        when(session42.getUserProperties()).thenReturn(new HashMap<>());

        Session session99 = mock(Session.class);
        RemoteEndpoint.Async remote99 = mock(RemoteEndpoint.Async.class);
        when(session99.isOpen()).thenReturn(true);
        when(session99.getAsyncRemote()).thenReturn(remote99);
        when(session99.getUserProperties()).thenReturn(new HashMap<>());

        EndpointConfig cfg42 = mock(EndpointConfig.class);
        when(cfg42.getUserProperties()).thenReturn(Map.of("citizenId", "cit-42"));
        EndpointConfig cfg99 = mock(EndpointConfig.class);
        when(cfg99.getUserProperties()).thenReturn(Map.of("citizenId", "cit-99"));

        NotificationWebSocketEndpoint ws = new NotificationWebSocketEndpoint();
        ws.onOpen(session42, cfg42);
        ws.onOpen(session99, cfg99);

        // 2. In-memory store backing NotificationHistoryService
        Map<UUID, UserNotification> store = new HashMap<>();
        EntityManager em = mock(EntityManager.class);
        doAnswer(inv -> {
            if (inv.getArgument(0) instanceof UserNotification un) {
                store.put(un.getId(), un);
            }
            return null;
        }).when(em).persist(any());
        when(em.find(eq(UserNotification.class), any(UUID.class)))
                .thenAnswer(inv -> store.get(inv.getArgument(1)));

        @SuppressWarnings("unchecked")
        TypedQuery<UserNotification> emptyEventQuery = mock(TypedQuery.class);
        when(emptyEventQuery.setParameter(anyString(), any())).thenReturn(emptyEventQuery);
        when(emptyEventQuery.setMaxResults(anyInt())).thenReturn(emptyEventQuery);
        when(emptyEventQuery.getResultList()).thenReturn(List.of());

        @SuppressWarnings("unchecked")
        TypedQuery<UserNotification> listQuery = mock(TypedQuery.class);
        when(listQuery.setParameter(anyString(), any())).thenReturn(listQuery);
        when(listQuery.setFirstResult(anyInt())).thenReturn(listQuery);
        when(listQuery.setMaxResults(anyInt())).thenReturn(listQuery);
        when(listQuery.getResultList()).thenAnswer(inv -> store.values().stream()
                .filter(n -> "cit-42".equals(n.getCitizenId()))
                .sorted(Comparator.comparing(UserNotification::getCreatedAt).reversed())
                .toList());

        @SuppressWarnings("unchecked")
        TypedQuery<Long> countQuery = mock(TypedQuery.class);
        when(countQuery.setParameter(anyString(), any())).thenReturn(countQuery);
        when(countQuery.getSingleResult()).thenAnswer(inv -> store.values().stream()
                .filter(n -> "cit-42".equals(n.getCitizenId()) && !n.isRead()).count());

        when(em.createQuery(contains("n.eventId = :eid"), eq(UserNotification.class))).thenReturn(emptyEventQuery);
        when(em.createQuery(contains("n.citizenId = :cid ORDER BY"), eq(UserNotification.class))).thenReturn(listQuery);
        when(em.createQuery(anyString(), eq(Long.class))).thenReturn(countQuery);

        NotificationHistoryService historyService = new NotificationHistoryService();
        Field emField = NotificationHistoryService.class.getDeclaredField("em");
        emField.setAccessible(true);
        emField.set(historyService, em);

        // 3. Push notification for cit-42
        UserNotification notif = historyService.recordAndPush(
                UUID.randomUUID(), "cit-42", "AppointmentBooked",
                "Confirmation rendez-vous ann-1", "Rendez-vous confirmé");

        // Only cit-42 receives the WebSocket message, never cit-99
        verify(remote42, times(1)).sendText(contains("Confirmation rendez-vous ann-1"));
        verify(remote99, never()).sendText(anyString());

        // 4. Simulated SMS works without error
        new SimulatedSmsSender().send("cit-42", "Confirmation rendez-vous ann-1", "demo-001");

        // 5. After reconnect, cit-42 sees unread item in history and marks it read; cit-99 cannot
        NotificationPage pageBefore = historyService.listForCitizen("cit-42", 0, 10);
        assertEquals(1, pageBefore.items().size());
        assertEquals(1, pageBefore.unreadCount());
        assertFalse(historyService.markAsRead(notif.getId(), "cit-99"));
        assertTrue(historyService.markAsRead(notif.getId(), "cit-42"));

        NotificationPage pageAfter = historyService.listForCitizen("cit-42", 0, 10);
        assertEquals(0, pageAfter.unreadCount());
        assertTrue(pageAfter.items().getFirst().isRead());

        ws.onClose(session42);
        ws.onClose(session99);
    }
}

