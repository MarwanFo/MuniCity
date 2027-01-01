package ma.municity.report;

import jakarta.jms.JMSContext;
import jakarta.jms.JMSProducer;
import jakarta.jms.Message;
import jakarta.jms.Queue;
import jakarta.jms.JMSConsumer;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReportQueueTest {
    @Test
    void pendingOutboxIsPublishedPersistentlyAndMarkedSent() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        ReportPriorityService priority = mock(ReportPriorityService.class);
        ActiveMQConnectionFactory factory = mock(ActiveMQConnectionFactory.class);
        JMSContext jms = mock(JMSContext.class);
        JMSProducer producer = mock(JMSProducer.class);
        Queue destination = mock(Queue.class);
        UUID id = UUID.randomUUID();
        when(db.queryForList(anyString(), eq(UUID.class))).thenReturn(List.of(id));
        when(factory.createContext(eq("broker"), eq("secret"), eq(JMSContext.AUTO_ACKNOWLEDGE))).thenReturn(jms);
        when(jms.createQueue("municity.reports")).thenReturn(destination);
        when(jms.createProducer()).thenReturn(producer);
        when(producer.setDeliveryMode(anyInt())).thenReturn(producer);
        ReportQueue queue = spy(new ReportQueue(db, priority, "tcp://localhost:61616", "broker", "secret"));
        doReturn(factory).when(queue).connectionFactory();
        queue.publish();
        verify(producer).send(destination, id.toString());
        verify(db).update(contains("SET sent_at"), eq(id));
    }

    @Test
    void consumedReportIsClassifiedBeforeAcknowledgement() throws Exception {
        JdbcTemplate db = mock(JdbcTemplate.class);
        ReportPriorityService priority = mock(ReportPriorityService.class);
        ActiveMQConnectionFactory factory = mock(ActiveMQConnectionFactory.class);
        JMSContext jms = mock(JMSContext.class);
        Queue destination = mock(Queue.class);
        JMSConsumer consumer = mock(JMSConsumer.class);
        Message message = mock(Message.class);
        UUID id = UUID.randomUUID();
        when(factory.createContext(eq("broker"), eq("secret"), eq(JMSContext.CLIENT_ACKNOWLEDGE))).thenReturn(jms);
        when(jms.createQueue("municity.reports")).thenReturn(destination);
        when(jms.createConsumer(destination)).thenReturn(consumer);
        when(consumer.receive(200)).thenReturn(message);
        when(message.getBody(String.class)).thenReturn(id.toString());
        ReportQueue queue = spy(new ReportQueue(db, priority, "tcp://localhost:61616", "broker", "secret"));
        doReturn(factory).when(queue).connectionFactory();
        queue.consume();
        var order = inOrder(priority, message);
        order.verify(priority).classify(id);
        order.verify(message).acknowledge();
    }

    @Test
    void invalidQueueMessageIsRetriedForDeadLetterHandling() throws Exception {
        JdbcTemplate db = mock(JdbcTemplate.class);
        ReportPriorityService priority = mock(ReportPriorityService.class);
        ActiveMQConnectionFactory factory = mock(ActiveMQConnectionFactory.class);
        JMSContext jms = mock(JMSContext.class);
        Queue destination = mock(Queue.class);
        JMSConsumer consumer = mock(JMSConsumer.class);
        Message message = mock(Message.class);
        when(factory.createContext(eq("broker"), eq("secret"), eq(JMSContext.CLIENT_ACKNOWLEDGE))).thenReturn(jms);
        when(jms.createQueue("municity.reports")).thenReturn(destination);
        when(jms.createConsumer(destination)).thenReturn(consumer);
        when(consumer.receive(200)).thenReturn(message);
        when(message.getBody(String.class)).thenReturn("invalid-uuid");
        ReportQueue queue = spy(new ReportQueue(db, priority, "tcp://localhost:61616", "broker", "secret"));
        doReturn(factory).when(queue).connectionFactory();
        queue.consume();
        verify(jms).recover();
        verify(message, never()).acknowledge();
    }
}
