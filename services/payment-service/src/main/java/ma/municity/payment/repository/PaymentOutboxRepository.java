package ma.municity.payment.repository;

import ma.municity.payment.model.PaymentOutboxEvent;
import ma.municity.payment.model.PaymentOutboxEvent.OutboxStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PaymentOutboxRepository extends JpaRepository<PaymentOutboxEvent, UUID> {
    List<PaymentOutboxEvent> findByStatusOrderByCreatedAtAsc(OutboxStatus status);
}

