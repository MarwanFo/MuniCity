package ma.municity.notification.service;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ma.municity.notification.model.DeliveryAttempt;
import ma.municity.notification.model.NotificationJob;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Journalise chaque tentative et erreur par canal dans une transaction indépendante
 * (REQUIRES_NEW) afin que la trace persiste même si le MDB annule la transaction JMS
 * pour déclencher une reprise Artemis.
 */
@Stateless
public class NotificationAttemptRecorder {

    public static final String CHANNEL_EMAIL = "EMAIL";
    public static final int DEFAULT_MAX_ATTEMPTS = 3;

    @PersistenceContext(unitName = "notifications")
    EntityManager em;

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void recordSent(UUID jobId) {
        NotificationJob job = em.find(NotificationJob.class, jobId);
        if (job == null || job.isSent()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        int attemptNumber = job.nextAttemptNumber();
        job.markSent(now);
        em.persist(new DeliveryAttempt(
                UUID.randomUUID(), jobId, CHANNEL_EMAIL, attemptNumber,
                "SENT", null, null, now
        ));
        em.flush();
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public String recordFailure(UUID jobId, String errorCode, String errorMessage, int maxAttempts) {
        NotificationJob job = em.find(NotificationJob.class, jobId);
        if (job == null || job.isSent()) {
            return "SKIPPED";
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        int attemptNumber = job.nextAttemptNumber();
        String attemptStatus = attemptNumber >= maxAttempts ? "FAILED" : "RETRY";
        String summary = (errorCode == null ? "ERROR" : errorCode)
                + (errorMessage == null || errorMessage.isBlank() ? "" : ": " + errorMessage);
        job.recordFailure(summary, maxAttempts, now);
        em.persist(new DeliveryAttempt(
                UUID.randomUUID(), jobId, CHANNEL_EMAIL, attemptNumber,
                attemptStatus, errorCode, errorMessage, now
        ));
        em.flush();
        return attemptStatus;
    }
}

