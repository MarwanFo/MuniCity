package ma.municity.notification.messaging;

import jakarta.annotation.Resource;
import jakarta.ejb.ActivationConfigProperty;
import jakarta.ejb.MessageDriven;
import jakarta.ejb.MessageDrivenContext;
import jakarta.inject.Inject;
import jakarta.jms.Message;
import jakarta.jms.MessageListener;
import ma.municity.notification.email.EmailDeliveryException;
import ma.municity.notification.service.NotificationDispatchService;
import ma.municity.notification.service.NotificationDispatchService.DispatchResult;

import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Consommateur MDB sur la queue durable municity.notifications (F-26 / B06).
 * En cas d'indisponibilité SMTP, la tentative est tracée en REQUIRES_NEW puis
 * la transaction JMS est annulée pour reprise automatique par Artemis (jusqu'à DLQ).
 */
@MessageDriven(activationConfig = {
        @ActivationConfigProperty(propertyName = "destinationLookup", propertyValue = "java:/jms/queue/municity.notifications"),
        @ActivationConfigProperty(propertyName = "destinationType", propertyValue = "jakarta.jms.Queue"),
        @ActivationConfigProperty(propertyName = "acknowledgeMode", propertyValue = "Auto-acknowledge"),
        @ActivationConfigProperty(propertyName = "maxSession", propertyValue = "1")
})
public class NotificationQueueMdb implements MessageListener {

    private static final Logger LOG = Logger.getLogger(NotificationQueueMdb.class.getName());

    @Resource
    MessageDrivenContext context;

    @Inject
    NotificationDispatchService dispatchService;

    @Override
    public void onMessage(Message message) {
        String correlationId = safeProperty(message, "correlationId");
        String jobIdRaw = safeProperty(message, "jobId");
        if (jobIdRaw.isBlank()) {
            LOG.log(Level.WARNING, () -> "{\"event\":\"missing_job_id\",\"correlationId\":\"" + correlationId + "\"}");
            context.setRollbackOnly();
            return;
        }
        try {
            UUID jobId = UUID.fromString(jobIdRaw);
            DispatchResult result = dispatchService.dispatch(jobId);
            LOG.log(Level.INFO, () -> "{\"event\":\"email_dispatch\",\"result\":\"" + result.name()
                    + "\",\"correlationId\":\"" + correlationId + "\"}");
        } catch (EmailDeliveryException ex) {
            String code = sanitize(ex.getErrorCode());
            LOG.log(Level.WARNING, () -> "{\"event\":\"email_dispatch_retry\",\"errorCode\":\"" + code
                    + "\",\"correlationId\":\"" + correlationId + "\"}");
            context.setRollbackOnly();
        } catch (Exception ex) {
            String errorType = ex.getClass().getSimpleName();
            LOG.log(Level.SEVERE, () -> "{\"event\":\"email_dispatch_error\",\"error\":\"" + errorType
                    + "\",\"correlationId\":\"" + correlationId + "\"}");
            context.setRollbackOnly();
        }
    }

    private static String safeProperty(Message message, String name) {
        try {
            String v = message.getStringProperty(name);
            return v != null ? sanitize(v) : "";
        } catch (Exception ex) {
            return "";
        }
    }

    private static String sanitize(String input) {
        if (input == null) return "";
        return input.replaceAll("[\\r\\n\"\\\\]", "_");
    }
}

