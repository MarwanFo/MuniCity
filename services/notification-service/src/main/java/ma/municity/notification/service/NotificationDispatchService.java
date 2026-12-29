package ma.municity.notification.service;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ma.municity.notification.email.EmailComposer;
import ma.municity.notification.email.EmailDeliveryException;
import ma.municity.notification.email.EmailMessage;
import ma.municity.notification.email.EmailSender;
import ma.municity.notification.event.DomainEvent;
import ma.municity.notification.event.EventParser;
import ma.municity.notification.model.NotificationJob;
import ma.municity.notification.sms.SmsSender;

import java.util.UUID;

@Stateless
public class NotificationDispatchService {

    public enum DispatchResult {
        SENT,
        ALREADY_SENT,
        JOB_NOT_FOUND
    }

    @PersistenceContext(unitName = "notifications")
    EntityManager em;

    @Inject
    EmailSender emailSender;

    @Inject
    NotificationAttemptRecorder attemptRecorder;

    @Inject
    SmsSender smsSender;

    @Inject
    NotificationHistoryService historyService;

    @TransactionAttribute(TransactionAttributeType.SUPPORTS)
    public DispatchResult dispatch(UUID jobId) {
        NotificationJob job = em.find(NotificationJob.class, jobId);
        if (job == null) {
            return DispatchResult.JOB_NOT_FOUND;
        }
        if (job.isSent()) {
            return DispatchResult.ALREADY_SENT;
        }

        DomainEvent event = EventParser.parse(job.getPayloadJson());
        EmailMessage email = EmailComposer.compose(event);

        try {
            emailSender.send(email);
            attemptRecorder.recordSent(jobId);
            if (smsSender != null) {
                smsSender.send(event.citizenId(), email.subject(), event.correlationId());
            }
            if (historyService != null) {
                historyService.recordAndPush(
                        event.eventId(), event.citizenId(), event.type(), email.subject(), email.body());
            }
            return DispatchResult.SENT;
        } catch (EmailDeliveryException ex) {
            attemptRecorder.recordFailure(
                    jobId, ex.getErrorCode(), ex.getMessage(),
                    NotificationAttemptRecorder.DEFAULT_MAX_ATTEMPTS);
            throw ex;
        } catch (RuntimeException ex) {
            attemptRecorder.recordFailure(
                    jobId, ex.getClass().getSimpleName(), ex.getMessage(),
                    NotificationAttemptRecorder.DEFAULT_MAX_ATTEMPTS);
            throw new EmailDeliveryException("UNEXPECTED_DISPATCH_ERROR",
                    "Échec d'envoi (" + ex.getClass().getSimpleName() + ")", ex);
        }
    }
}

