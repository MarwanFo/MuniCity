package ma.municity.payment.service;

import tools.jackson.databind.node.JsonNodeFactory;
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

    public void recordTaxPaid(PaymentTransaction tx, UUID noticeId) {
        OffsetDateTime now = OffsetDateTime.now(CASABLANCA);
        String payload = JsonNodeFactory.instance.objectNode()
                .put("type", "TaxPaid")
                .put("paymentId", tx.getPaymentId())
                .put("noticeId", noticeId.toString())
                .put("referenceId", tx.getReferenceId())
                .put("citizenId", tx.getCitizenId())
                .put("amountMad", tx.getAmountMad()).toString();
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
                // Ne pas persister le corps de la réponse fiscale dans la file.
                ev.recordFailure(ex.getClass().getSimpleName(), MAX_ATTEMPTS);
            }
            outboxRepository.save(ev);
        }
        return sent;
    }
}

