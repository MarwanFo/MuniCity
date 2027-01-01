package ma.municity.notification.service;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ma.municity.notification.event.DomainEvent;
import ma.municity.notification.event.EventParser;
import ma.municity.notification.model.CancelledAppointment;
import ma.municity.notification.model.NotificationJob;
import ma.municity.notification.model.ReceivedEvent;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Stateless
public class NotificationIngestionService {

    public enum IngestionResult {
        QUEUED,
        DUPLICATE,
        IGNORED_LATE_BOOKING
    }

    @PersistenceContext(unitName = "notifications")
    EntityManager em;

    @Inject
    NotificationJobQueue jobQueue;

    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public IngestionResult ingest(String rawJson) {
        DomainEvent event = EventParser.parse(rawJson);

        if (em.find(ReceivedEvent.class, event.eventId()) != null) {
            return IngestionResult.DUPLICATE;
        }

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        // Si l'annulation est arrivée avant la réservation tardive, ignorer cette dernière.
        if (event.isAppointmentBooked()
                && em.find(CancelledAppointment.class, event.appointmentId()) != null) {
            em.persist(new ReceivedEvent(
                    event.eventId(),
                    event.type(),
                    event.correlationId(),
                    event.citizenId(),
                    event.appointmentId(),
                    null,
                    null,
                    event.occurredAt(),
                    now,
                    "IGNORED_LATE_BOOKING"
            ));
            em.flush();
            return IngestionResult.IGNORED_LATE_BOOKING;
        }

        em.persist(new ReceivedEvent(
                event.eventId(),
                event.type(),
                event.correlationId(),
                event.citizenId(),
                event.appointmentId(),
                event.applicationId(),
                event.decisionId(),
                event.occurredAt(),
                now,
                "QUEUED"
        ));

        if (event.isAppointmentCancelled()
                && em.find(CancelledAppointment.class, event.appointmentId()) == null) {
            em.persist(new CancelledAppointment(
                    event.appointmentId(),
                    event.eventId(),
                    event.reasonCode(),
                    event.occurredAt()
            ));
        }

        UUID jobId = UUID.randomUUID();
        NotificationJob job = new NotificationJob(
                jobId,
                event.eventId(),
                event.citizenId(),
                event.recipientEmail(),
                event.type(),
                event.correlationId(),
                event.rawJson(),
                now
        );
        em.persist(job);
        em.flush();

        jobQueue.enqueue(jobId, event);
        return IngestionResult.QUEUED;
    }
}

