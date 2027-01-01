package ma.municity.report;

import jakarta.jms.DeliveryMode;
import jakarta.jms.JMSContext;
import jakarta.jms.JMSException;
import jakarta.jms.JMSRuntimeException;
import jakarta.jms.Message;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

@Component
public class ReportQueue {
    private static final Logger LOG = LoggerFactory.getLogger(ReportQueue.class);
    private static final String QUEUE = "municity.reports";
    private final JdbcTemplate db;
    private final ReportPriorityService priority;
    private final String url, user, password;

    public ReportQueue(JdbcTemplate db, ReportPriorityService priority,
                       @Value("${REPORT_JMS_URL:}") String url,
                       @Value("${REPORT_JMS_USER:}") String user,
                       @Value("${REPORT_JMS_PASSWORD:}") String password) {
        this.db = db; this.priority = priority;
        this.url = url; this.user = user; this.password = password;
    }

    ActiveMQConnectionFactory connectionFactory() { return new ActiveMQConnectionFactory(url); }

    @Scheduled(fixedDelay = 2000)
    public void publish() {
        if (url.isBlank()) return;
        var pending = db.queryForList("SELECT report_id FROM report_outbox WHERE sent_at IS NULL ORDER BY created_at LIMIT 50", UUID.class);
        if (pending.isEmpty()) return;
        try (var factory = connectionFactory();
             JMSContext jms = factory.createContext(user, password, JMSContext.AUTO_ACKNOWLEDGE)) {
            for (UUID id : pending) {
                jms.createProducer().setDeliveryMode(DeliveryMode.PERSISTENT)
                        .send(jms.createQueue(QUEUE), id.toString());
                db.update("UPDATE report_outbox SET sent_at=now() WHERE report_id=? AND sent_at IS NULL", id);
            }
        } catch (JMSRuntimeException e) {
            // The outbox row remains pending and is retried by the next scheduled run.
            LOG.warn("Report queue publication failed; pending outbox entries will be retried", e);
        }
    }

    @Scheduled(fixedDelay = 2000)
    public void consume() {
        if (url.isBlank()) return;
        try (var factory = connectionFactory();
             JMSContext jms = factory.createContext(user, password, JMSContext.CLIENT_ACKNOWLEDGE);
             var consumer = jms.createConsumer(jms.createQueue(QUEUE))) {
            Message message = consumer.receive(200);
            if (message == null) return;
            try {
                priority.classify(UUID.fromString(message.getBody(String.class)));
                message.acknowledge();
            } catch (RuntimeException | JMSException failure) {
                jms.recover(); // Artemis retries then routes repeatedly failing messages to DLQ.
                LOG.warn("Report queue processing failed; message will be retried", failure);
            }
        } catch (JMSRuntimeException e) {
            // Broker reconnection is attempted on the next run.
            LOG.warn("Report queue connection failed; reconnecting on next run", e);
        }
    }
}
