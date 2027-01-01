package ma.municity.service;

import jakarta.annotation.PreDestroy;
import jakarta.ejb.Singleton;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.jms.DeliveryMode;
import jakarta.jms.JMSContext;
import jakarta.jms.JMSRuntimeException;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;

@Singleton
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class PublicationJms {

    private final String url;
    private final String utilisateur;
    private final String motDePasse;
    private ActiveMQConnectionFactory fabrique;

    public PublicationJms() {
        this(System.getenv("MUNICITY_JMS_URL"), System.getenv("MUNICITY_JMS_USER"),
                System.getenv("MUNICITY_JMS_PASSWORD"));
    }

    PublicationJms(String url, String utilisateur, String motDePasse) {
        this.url = url;
        this.utilisateur = utilisateur;
        this.motDePasse = motDePasse;
    }

    public boolean active() {
        return url != null && !url.isBlank();
    }

    // Envoi synchrone indépendant de la transaction qui marquera la ligne publiée.
    public boolean envoyer(String contenu, String correlation) {
        try {
            if (fabrique == null) {
                fabrique = new ActiveMQConnectionFactory(url);
                fabrique.setBlockOnDurableSend(true);
                fabrique.setCallTimeout(5000);
                fabrique.setInitialConnectAttempts(0);
                fabrique.setReconnectAttempts(0);
            }
            try (var contexte = fabrique.createContext(utilisateur, motDePasse, JMSContext.AUTO_ACKNOWLEDGE)) {
                contexte.createProducer()
                        .setDeliveryMode(DeliveryMode.PERSISTENT)
                        .setJMSCorrelationID(correlation)
                        .send(contexte.createTopic("municity.events"), contexte.createTextMessage(contenu));
                return true;
            }
        } catch (JMSRuntimeException indisponible) {
            return false;
        }
    }

    @PreDestroy
    void fermer() {
        if (fabrique != null) {
            fabrique.close();
        }
    }
}
