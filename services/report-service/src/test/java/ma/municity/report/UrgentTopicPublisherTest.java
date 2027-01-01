package ma.municity.report;

import jakarta.jms.JMSContext;
import jakarta.jms.JMSProducer;
import jakarta.jms.Topic;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class UrgentTopicPublisherTest {
    @Test
    void publishesPendingUrgentAlertPersistentlyAndMarksOutbox() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        ActiveMQConnectionFactory factory = mock(ActiveMQConnectionFactory.class);
        JMSContext context = mock(JMSContext.class);
        JMSProducer producer = mock(JMSProducer.class);
        Topic topic = mock(Topic.class);
        UUID id = UUID.randomUUID();
        when(db.queryForList(anyString(), eq(UUID.class))).thenReturn(List.of(id));
        when(factory.createContext("user", "password", JMSContext.AUTO_ACKNOWLEDGE)).thenReturn(context);
        when(context.createTopic("municity.report-alerts")).thenReturn(topic);
        when(context.createProducer()).thenReturn(producer);
        when(producer.setDeliveryMode(jakarta.jms.DeliveryMode.PERSISTENT)).thenReturn(producer);
        UrgentTopicPublisher publisher = spy(new UrgentTopicPublisher(db, "tcp://localhost:61616", "user", "password"));
        doReturn(factory).when(publisher).connectionFactory();

        publisher.publish();

        verify(producer).send(topic, id.toString());
        verify(db).update(contains("published_at=now()"), eq(id));
    }
}
