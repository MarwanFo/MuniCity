package ma.municity.tax.service;

import ma.municity.tax.model.TaxNotice;

import java.util.UUID;

public interface TaxEventPublisher {
    void publishTaxOverdueReminder(UUID eventId, TaxNotice notice, int monthsOverdue, String correlationId);
}

