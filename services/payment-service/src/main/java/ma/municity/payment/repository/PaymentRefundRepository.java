package ma.municity.payment.repository;

import ma.municity.payment.model.PaymentRefund;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRefundRepository extends JpaRepository<PaymentRefund, UUID> {
    Optional<PaymentRefund> findByIdempotencyKey(String idempotencyKey);
    List<PaymentRefund> findByCreatedAtBetween(OffsetDateTime start, OffsetDateTime end);
}

