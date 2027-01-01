package ma.municity.report;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

@Component
public class UrgentAlertService {
    private static final Logger LOG = LoggerFactory.getLogger(UrgentAlertService.class);
    private final JdbcTemplate db;
    private final JavaMailSender mail;
    private final String manager, onCall;

    public UrgentAlertService(JdbcTemplate db, JavaMailSender mail,
                              @Value("${REPORT_MANAGER_EMAIL:}") String manager,
                              @Value("${REPORT_ONCALL_EMAIL:}") String onCall) {
        this.db = db; this.mail = mail; this.manager = manager; this.onCall = onCall;
    }

    @Scheduled(fixedDelay = 2000)
    public void sendPending() {
        if (manager.isBlank() || onCall.isBlank()) return;
        for (UUID id : db.queryForList("SELECT report_id FROM report_alert WHERE sent_at IS NULL ORDER BY created_at LIMIT 50", UUID.class)) {
            var details = db.queryForMap("SELECT category,latitude,longitude FROM report WHERE id=?", id);
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom("signalements@municity.local");
            message.setTo(manager, onCall);
            message.setSubject("Signalement urgent " + id);
            message.setText("Signalement " + id + " : " + details.get("category") + " à "
                    + details.get("latitude") + ", " + details.get("longitude") + ". Connectez-vous au portail MuniCity.");
            try {
                mail.send(message);
                db.update("UPDATE report_alert SET sent_at=now() WHERE report_id=? AND sent_at IS NULL", id);
            } catch (MailException e) {
                LOG.warn("Urgent report email failed; alert will be retried", e);
                return; // Retry while preserving the pending alert.
            }
        }
    }
}
