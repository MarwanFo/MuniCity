package ma.municity.service;

import jakarta.annotation.PreDestroy;
import jakarta.ejb.DependsOn;
import jakarta.ejb.EJB;
import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.jms.DeliveryMode;
import jakarta.jms.JMSContext;
import jakarta.jms.JMSException;
import jakarta.jms.JMSRuntimeException;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;

import java.util.UUID;
import java.util.logging.Logger;

// File interne distincte du topic des notifications aux citoyens.
@Singleton
@Startup
@DependsOn("DatabaseMigration")
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class CanalInstructeur {
    static final String FILE = "municity.completude";
    private static final Logger LOG = Logger.getLogger(CanalInstructeur.class.getName());
    private final String url;
    private final String utilisateur;
    private final String secret;
    private ActiveMQConnectionFactory fabrique;
    @EJB
    ReceptionAlerte reception;

    public CanalInstructeur() {
        this(System.getenv("MUNICITY_JMS_URL"), System.getenv("MUNICITY_JMS_USER"),
                System.getenv("MUNICITY_JMS_PASSWORD"));
    }

    CanalInstructeur(String url, String utilisateur, String secret) {
        this.url = url;
        this.utilisateur = utilisateur;
        this.secret = secret;
    }

    public boolean actif() {
        return url != null && !url.isBlank();
    }

    private JMSContext connexion(int mode) {
        if (fabrique == null) {
            fabrique = new ActiveMQConnectionFactory(url);
            fabrique.setBlockOnDurableSend(true);
            fabrique.setCallTimeout(5000);
            fabrique.setInitialConnectAttempts(0);
            fabrique.setReconnectAttempts(0);
        }
        return fabrique.createContext(utilisateur, secret, mode);
    }

    public boolean envoyer(UUID evenement, UUID destinataire, String correlation) {
        try (var jms = connexion(JMSContext.AUTO_ACKNOWLEDGE)) {
            jms.createProducer().setDeliveryMode(DeliveryMode.PERSISTENT)
                    .setJMSCorrelationID(correlation).setJMSType("DossierSousReserve")
                    .setProperty("instructeurId", destinataire.toString())
                    .send(jms.createQueue(FILE), evenement.toString());
            return true;
        } catch (JMSRuntimeException panne) {
            return false;
        }
    }

    @Schedule(hour = "*", minute = "*", second = "*/5", persistent = false)
    public void recevoir() {
        if (!actif()) return;
        try (var jms = connexion(JMSContext.CLIENT_ACKNOWLEDGE);
             var lecteur = jms.createConsumer(jms.createQueue(FILE))) {
            var message = lecteur.receive(200);
            if (message == null) return;
            if (!"DossierSousReserve".equals(message.getJMSType())) {
                jms.recover();
                return;
            }
            // Le commit de la réception précède l'acquittement. Le rejeu reste idempotent.
            reception.enregistrer(message.getBody(String.class), message.getStringProperty("instructeurId"));
            message.acknowledge();
        } catch (JMSException | JMSRuntimeException panne) {
            LOG.warning("Lecture de la file de complétude indisponible");
        }
    }

    @PreDestroy
    void fermer() {
        if (fabrique != null) fabrique.close();
    }
}
