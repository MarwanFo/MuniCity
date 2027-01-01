package ma.municity.report;

import jakarta.jms.DeliveryMode;
import jakarta.jms.JMSContext;
import jakarta.jms.JMSRuntimeException;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class UrgentTopicPublisher {
    private static final Logger LOG = LoggerFactory.getLogger(UrgentTopicPublisher.class);
    private final JdbcTemplate db;
    private final String url, user, password;

    public UrgentTopicPublisher(JdbcTemplate db,
            @Value("${REPORT_JMS_URL:}") String url,
            @Value("${REPORT_JMS_USER:}") String user,
            @Value("${REPORT_JMS_PASSWORD:}") String password) {
        this.db = db;
        this.url = url;
        this.user = user;
        this.password = password;
    }

    ActiveMQConnectionFactory connectionFactory() { return new ActiveMQConnectionFactory(url); }

    @Scheduled(fixedDelay = 2000)
    public void publish() {
        if (url.isBlank()) return;
        var ids = db.queryForList("SELECT report_id FROM report_alert WHERE published_at IS NULL ORDER BY created_at LIMIT 50", UUID.class);
        if (ids.isEmpty()) return;
        try (var factory = connectionFactory();
             JMSContext context = factory.createContext(user, password, JMSContext.AUTO_ACKNOWLEDGE)) {
            for (UUID id : ids) {
                context.createProducer().setDeliveryMode(DeliveryMode.PERSISTENT)
                        .send(context.createTopic("municity.report-alerts"), id.toString());
                db.update("UPDATE report_alert SET published_at=now() WHERE report_id=? AND published_at IS NULL", id);
            }
        } catch (JMSRuntimeException failure) {
            LOG.warn("Urgent report topic unavailable; publication will be retried", failure);
        }
    }
}
