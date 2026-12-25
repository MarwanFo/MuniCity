package ma.municity.notification.sms;

import jakarta.enterprise.context.ApplicationScoped;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Canal SMS simulé (F-26) : journalise l'envoi sans exposer de contenu sensible.
 */
@ApplicationScoped
public class SimulatedSmsSender implements SmsSender {

    private static final Logger LOG = Logger.getLogger(SimulatedSmsSender.class.getName());

    @Override
    public void send(String citizenId, String messageText, String correlationId) {
        LOG.log(Level.INFO, () -> "{\"event\":\"sms_simulated\",\"citizenId\":\""
                + sanitize(citizenId) + "\",\"length\":"
                + (messageText != null ? messageText.length() : 0)
                + ",\"correlationId\":\"" + sanitize(correlationId) + "\"}");
    }

    private static String sanitize(String input) {
        return input == null ? "" : input.replaceAll("[\\r\\n\"\\\\]", "_");
    }
}

