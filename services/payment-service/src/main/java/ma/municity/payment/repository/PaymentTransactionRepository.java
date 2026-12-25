package ma.municity.payment.repository;

import ma.municity.payment.model.PaymentTransaction;
import ma.municity.payment.model.PaymentTransaction.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, UUID> {
    Optional<PaymentTransaction> findByIdempotencyKey(String idempotencyKey);
    Optional<PaymentTransaction> findByPaymentId(String paymentId);
    boolean existsByReferenceIdAndStatus(String referenceId, PaymentStatus status);
    List<PaymentTransaction> findByCitizenIdOrderByCreatedAtDesc(String citizenId);
    List<PaymentTransaction> findAllByOrderByCreatedAtDesc();
    List<PaymentTransaction> findByPaidAtBetween(OffsetDateTime start, OffsetDateTime end);

    @Query(value = "SELECT NEXT VALUE FOR receipt_seq", nativeQuery = true)
    long nextReceiptSequence();
}

