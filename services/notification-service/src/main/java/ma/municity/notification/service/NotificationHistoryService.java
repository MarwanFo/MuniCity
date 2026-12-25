package ma.municity.notification.service;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ma.municity.notification.model.UserNotification;
import ma.municity.notification.ws.NotificationWebSocketEndpoint;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Stateless
public class NotificationHistoryService {

    public static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");

    public record NotificationPage(List<UserNotification> items, long totalItems, long unreadCount, int page, int size) {
    }

    @PersistenceContext(unitName = "notifications")
    EntityManager em;

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public UserNotification recordAndPush(UUID eventId, String citizenId, String eventType,
                                          String subject, String bodyText) {
        List<UserNotification> existing = em.createQuery(
                        "SELECT n FROM UserNotification n WHERE n.eventId = :eid", UserNotification.class)
                .setParameter("eid", eventId)
                .setMaxResults(1)
                .getResultList();
        if (!existing.isEmpty()) {
            return existing.getFirst();
        }
        UserNotification created = new UserNotification(
                UUID.randomUUID(),
                eventId,
                citizenId,
                eventType,
                subject,
                bodyText,
                OffsetDateTime.now(CASABLANCA)
        );
        em.persist(created);
        em.flush();
        NotificationWebSocketEndpoint.pushToCitizen(created);
        return created;
    }

    @TransactionAttribute(TransactionAttributeType.SUPPORTS)
    public NotificationPage listForCitizen(String citizenId, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(50, Math.max(1, size));

        List<UserNotification> items = em.createQuery(
                        "SELECT n FROM UserNotification n WHERE n.citizenId = :cid ORDER BY n.createdAt DESC",
                        UserNotification.class)
                .setParameter("cid", citizenId)
                .setFirstResult(safePage * safeSize)
                .setMaxResults(safeSize)
                .getResultList();

        long total = em.createQuery(
                        "SELECT COUNT(n) FROM UserNotification n WHERE n.citizenId = :cid", Long.class)
                .setParameter("cid", citizenId)
                .getSingleResult();

        long unread = em.createQuery(
                        "SELECT COUNT(n) FROM UserNotification n WHERE n.citizenId = :cid AND n.read = false",
                        Long.class)
                .setParameter("cid", citizenId)
                .getSingleResult();

        return new NotificationPage(items, total, unread, safePage, safeSize);
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public boolean markAsRead(UUID notificationId, String citizenId) {
        UserNotification n = em.find(UserNotification.class, notificationId);
        if (n == null || !n.getCitizenId().equals(citizenId)) {
            return false;
        }
        n.markRead(OffsetDateTime.now(CASABLANCA));
        em.flush();
        return true;
    }
}

