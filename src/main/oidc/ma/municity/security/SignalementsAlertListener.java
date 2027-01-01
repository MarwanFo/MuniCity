package ma.municity.security;

import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.jms.JMSContext;
import jakarta.jms.JMSException;
import jakarta.jms.JMSRuntimeException;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;

import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

@Singleton
@Startup
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class SignalementsAlertListener {
    private static final Logger LOG = Logger.getLogger(SignalementsAlertListener.class.getName());
    private final String url, user, password;

    public SignalementsAlertListener() {
        this(System.getenv("MUNICITY_JMS_URL"), System.getenv("MUNICITY_JMS_USER"),
                System.getenv("MUNICITY_JMS_PASSWORD"));
    }

    SignalementsAlertListener(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    ActiveMQConnectionFactory connectionFactory() { return new ActiveMQConnectionFactory(url); }

    @Schedule(second = "*/2", minute = "*", hour = "*", persistent = false)
    public void receive() {
        if (url == null || url.isBlank()) return;
        try (var factory = connectionFactory();
             JMSContext context = factory.createContext(user, password, JMSContext.CLIENT_ACKNOWLEDGE)) {
            context.setClientID("municity-core-report-alerts");
            try (var consumer = context.createDurableConsumer(
                    context.createTopic("municity.report-alerts"), "core-report-alerts")) {
                for (int count = 0; count < 100; count++) {
                    var message = count == 0 ? consumer.receive(200) : consumer.receiveNoWait();
                    if (message == null) break;
                    try {
                        SignalementsWebSocket.alert(UUID.fromString(message.getBody(String.class)));
                        message.acknowledge();
                    } catch (Exception invalid) {
                        LOG.log(Level.WARNING, "Invalid urgent report alert", invalid);
                        message.acknowledge();
                    }
                }
            }
        } catch (JMSRuntimeException | JMSException failure) {
            LOG.log(Level.WARNING, "Urgent alert subscription unavailable; retrying", failure);
        }
    }
}
