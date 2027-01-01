package ma.municity.security;

import jakarta.jms.JMSContext;
import jakarta.jms.JMSConsumer;
import jakarta.jms.Message;
import jakarta.jms.Topic;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.mockito.Mockito.*;

class SignalementsAlertListenerTest {
    @Test
    void disabledListenerDoesNotOpenBroker() {
        SignalementsAlertListener listener = spy(new SignalementsAlertListener("", "user", "password"));
        listener.receive();
        verify(listener, never()).connectionFactory();
    }

    @Test
    void consumesDurableTopicAndAcknowledgesAlert() throws Exception {
        ActiveMQConnectionFactory factory = mock(ActiveMQConnectionFactory.class);
        JMSContext context = mock(JMSContext.class);
        JMSConsumer consumer = mock(JMSConsumer.class);
        Topic topic = mock(Topic.class);
        Message message = mock(Message.class);
        UUID id = UUID.randomUUID();
        when(factory.createContext("user", "password", JMSContext.CLIENT_ACKNOWLEDGE)).thenReturn(context);
        when(context.createTopic("municity.report-alerts")).thenReturn(topic);
        when(context.createDurableConsumer(topic, "core-report-alerts")).thenReturn(consumer);
        when(consumer.receive(200)).thenReturn(message);
        when(message.getBody(String.class)).thenReturn(id.toString());
        SignalementsAlertListener listener = spy(new SignalementsAlertListener("tcp://localhost:61616", "user", "password"));
        doReturn(factory).when(listener).connectionFactory();

        listener.receive();

        verify(context).setClientID("municity-core-report-alerts");
        verify(message).acknowledge();
        verify(consumer).receiveNoWait();
    }

    @Test
    void invalidAlertIsAcknowledgedAndDoesNotBlockLaterMessages() throws Exception {
        ActiveMQConnectionFactory factory = mock(ActiveMQConnectionFactory.class);
        JMSContext context = mock(JMSContext.class);
        JMSConsumer consumer = mock(JMSConsumer.class);
        Topic topic = mock(Topic.class);
        Message bad = mock(Message.class);
        Message good = mock(Message.class);
        when(factory.createContext("user", "password", JMSContext.CLIENT_ACKNOWLEDGE)).thenReturn(context);
        when(context.createTopic("municity.report-alerts")).thenReturn(topic);
        when(context.createDurableConsumer(topic, "core-report-alerts")).thenReturn(consumer);
        when(consumer.receive(200)).thenReturn(bad);
        when(consumer.receiveNoWait()).thenReturn(good, null);
        when(bad.getBody(String.class)).thenReturn("invalid");
        when(good.getBody(String.class)).thenReturn(UUID.randomUUID().toString());
        SignalementsAlertListener listener = spy(new SignalementsAlertListener("tcp://localhost:61616", "user", "password"));
        doReturn(factory).when(listener).connectionFactory();

        listener.receive();

        verify(bad).acknowledge();
        verify(good).acknowledge();
    }
}
