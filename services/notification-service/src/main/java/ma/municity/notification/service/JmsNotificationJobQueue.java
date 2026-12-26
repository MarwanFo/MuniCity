package ma.municity.notification.service;

import jakarta.annotation.Resource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.jms.ConnectionFactory;
import jakarta.jms.DeliveryMode;
import jakarta.jms.JMSContext;
import jakarta.jms.JMSProducer;
import jakarta.jms.Queue;
import jakarta.jms.TextMessage;
import ma.municity.notification.event.DomainEvent;

import java.util.UUID;

@ApplicationScoped
public class JmsNotificationJobQueue implements NotificationJobQueue {

    @Resource(lookup = "java:/jms/NotificationCF")
    ConnectionFactory connectionFactory;

    @Resource(lookup = "java:/jms/queue/municity.notifications")
    Queue notificationsQueue;

    @Override
    public void enqueue(UUID jobId, DomainEvent event) {
        try (JMSContext jms = connectionFactory.createContext(JMSContext.SESSION_TRANSACTED)) {
            TextMessage msg = jms.createTextMessage(event.rawJson());
            msg.setStringProperty("jobId", jobId.toString());
            msg.setStringProperty("eventId", event.eventId().toString());
            msg.setStringProperty("eventType", event.type());
            msg.setStringProperty("correlationId", event.correlationId());
            JMSProducer producer = jms.createProducer();
            producer.setDeliveryMode(DeliveryMode.PERSISTENT);
            producer.send(notificationsQueue, msg);
        } catch (Exception ex) {
            throw new IllegalStateException("Impossible d'enfiler le travail de notification", ex);
        }
    }
}

