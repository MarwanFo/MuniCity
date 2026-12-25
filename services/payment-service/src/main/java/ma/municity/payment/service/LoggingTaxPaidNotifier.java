package ma.municity.payment.service;

import ma.municity.payment.model.PaymentOutboxEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingTaxPaidNotifier implements TaxPaidNotifier {

    private static final Logger LOG = LoggerFactory.getLogger(LoggingTaxPaidNotifier.class);

    @Override
    public void publish(PaymentOutboxEvent event) {
        LOG.info("{\"event\":\"{}\",\"eventId\":\"{}\",\"aggregateId\":\"{}\"}",
                event.getEventType(), event.getEventId(), event.getAggregateId());
    }
}

