package ma.municity.payment.service;

import ma.municity.payment.model.PaymentOutboxEvent;

public interface TaxPaidNotifier {
    void publish(PaymentOutboxEvent event);
}

