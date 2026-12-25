package ma.municity.payment.service;

import ma.municity.payment.model.PaymentOutboxEvent;
import ma.municity.payment.model.PaymentOutboxEvent.OutboxStatus;
import ma.municity.payment.model.PaymentTransaction;
import ma.municity.payment.repository.PaymentOutboxRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Service
public class PaymentOutboxService {

    private static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");
    private static final int MAX_ATTEMPTS = 5;

    private final PaymentOutboxRepository outboxRepository;
    private final TaxPaidNotifier notifier;

    public PaymentOutboxService(PaymentOutboxRepository outboxRepository, TaxPaidNotifier notifier) {
        this.outboxRepository = outboxRepository;
        this.notifier = notifier;
    }

    public void recordTaxPaid(PaymentTransaction tx) {
        OffsetDateTime now = OffsetDateTime.now(CASABLANCA);
        String payload = String.format(
                "{\"type\":\"TaxPaid\",\"paymentId\":\"%s\",\"referenceId\":\"%s\",\"citizenId\":\"%s\",\"amountMad\":%s}",
                tx.getPaymentId(), tx.getReferenceId(), tx.getCitizenId(), tx.getAmountMad().toPlainString());
        outboxRepository.save(new PaymentOutboxEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "TaxPaid",
                tx.getPaymentId(),
                payload,
                now
        ));
    }

    @Scheduled(fixedDelayString = "${municity.exemption.recalculate-fixed-delay-ms:30000}")
    @Transactional
    public int dispatchPending() {
        List<PaymentOutboxEvent> pending = outboxRepository.findByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING);
        int sent = 0;
        OffsetDateTime now = OffsetDateTime.now(CASABLANCA);
        for (PaymentOutboxEvent ev : pending) {
            try {
                notifier.publish(ev);
                ev.markSent(now);
                sent++;
            } catch (RuntimeException ex) {
                ev.recordFailure(ex.getMessage(), MAX_ATTEMPTS);
            }
            outboxRepository.save(ev);
        }
        return sent;
    }
}

