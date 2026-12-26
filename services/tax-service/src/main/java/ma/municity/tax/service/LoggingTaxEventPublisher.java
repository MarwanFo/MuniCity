package ma.municity.tax.service;

import ma.municity.tax.model.TaxNotice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Émetteur d'événements fiscaux (alertes et relances RM-04 vers municity.events).
 * Journalise l'enveloppe structurée avec correlationId (sans exposer d'email ni de trace).
 */
@Component
public class LoggingTaxEventPublisher implements TaxEventPublisher {

    private static final Logger LOG = LoggerFactory.getLogger(LoggingTaxEventPublisher.class);

    @Override
    public void publishTaxOverdueReminder(UUID eventId, TaxNotice notice, int monthsOverdue, String correlationId) {
        LOG.info("{\"event\":\"TaxOverdueReminder\",\"eventId\":\"{}\",\"noticeRef\":\"{}\",\"citizenId\":\"{}\",\"monthsOverdue\":{},\"totalMad\":{},\"correlationId\":\"{}\"}",
                eventId, notice.getReference(), notice.getCitizenId(), monthsOverdue,
                notice.getTotalAmountMad(), correlationId);
    }
}

