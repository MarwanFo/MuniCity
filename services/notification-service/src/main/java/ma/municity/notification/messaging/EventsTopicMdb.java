package ma.municity.notification.messaging;

import jakarta.annotation.Resource;
import jakarta.ejb.ActivationConfigProperty;
import jakarta.ejb.MessageDriven;
import jakarta.ejb.MessageDrivenContext;
import jakarta.inject.Inject;
import jakarta.jms.Message;
import jakarta.jms.MessageListener;
import jakarta.jms.TextMessage;
import ma.municity.notification.event.InvalidEventException;
import ma.municity.notification.service.NotificationIngestionService;
import ma.municity.notification.service.NotificationIngestionService.IngestionResult;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Consommateur MDB durable sur le topic municity.events (F-25 / B05).
 * En cas de message illisible, invalide ou d'échec temporaire, la transaction est annulée
 * afin qu'Artemis effectue des tentatives bornées (3 par défaut) avant envoi vers DLQ.
 */
@MessageDriven(activationConfig = {
        @ActivationConfigProperty(propertyName = "destinationLookup", propertyValue = "java:/jms/topic/municity.events"),
        @ActivationConfigProperty(propertyName = "destinationType", propertyValue = "jakarta.jms.Topic"),
        @ActivationConfigProperty(propertyName = "subscriptionDurability", propertyValue = "Durable"),
        @ActivationConfigProperty(propertyName = "clientId", propertyValue = "notification-service"),
        @ActivationConfigProperty(propertyName = "subscriptionName", propertyValue = "notification-service-events"),
        @ActivationConfigProperty(propertyName = "acknowledgeMode", propertyValue = "Auto-acknowledge"),
        @ActivationConfigProperty(propertyName = "maxSession", propertyValue = "1")
})
public class EventsTopicMdb implements MessageListener {

    private static final Logger LOG = Logger.getLogger(EventsTopicMdb.class.getName());

    @Resource
    MessageDrivenContext context;

    @Inject
    NotificationIngestionService ingestionService;

    @Override
    public void onMessage(Message message) {
        String correlationId = safeCorrelationId(message);
        if (!(message instanceof TextMessage textMessage)) {
            LOG.log(Level.WARNING, () -> "{\"event\":\"invalid_message_type\",\"correlationId\":\"" + correlationId + "\"}");
            context.setRollbackOnly();
            return;
        }
        try {
            String body = textMessage.getText();
            IngestionResult result = ingestionService.ingest(body);
            LOG.log(Level.INFO, () -> "{\"event\":\"jms_consumed\",\"result\":\"" + result.name()
                    + "\",\"correlationId\":\"" + correlationId + "\"}");
        } catch (InvalidEventException ex) {
            // Ne jamais journaliser le corps du message ni l'adresse e-mail.
            String reason = sanitize(ex.getMessage());
            LOG.log(Level.WARNING, () -> "{\"event\":\"invalid_event_payload\",\"correlationId\":\""
                    + correlationId + "\",\"reason\":\"" + reason + "\"}");
            context.setRollbackOnly();
        } catch (Exception ex) {
            String errorType = ex.getClass().getSimpleName();
            LOG.log(Level.SEVERE, () -> "{\"event\":\"ingestion_failed\",\"correlationId\":\""
                    + correlationId + "\",\"error\":\"" + errorType + "\"}");
            context.setRollbackOnly();
        }
    }

    private static String safeCorrelationId(Message message) {
        try {
            String cid = message.getStringProperty("correlationId");
            return cid != null && !cid.isBlank() ? sanitize(cid) : "unknown";
        } catch (Exception ex) {
            return "unknown";
        }
    }

    private static String sanitize(String input) {
        if (input == null) return "";
        return input.replaceAll("[\\r\\n\"\\\\]", "_");
    }
}

