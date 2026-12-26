package ma.municity.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "payment_transaction")
public class PaymentTransaction {

    public enum PaymentMethod {
        CASH,
        CARD_SIMULATED,
        MOBILE_SIMULATED
    }

    public enum PaymentStatus {
        PENDING,
        EN_ATTENTE_REGISTRE_NATIONAL,
        PAID,
        FAILED,
        REFUNDED
    }

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "payment_id", nullable = false, unique = true, length = 64)
    private String paymentId;

    @Column(name = "reference_id", nullable = false, length = 128)
    private String referenceId;

    @Column(name = "citizen_id", nullable = false, length = 128)
    private String citizenId;

    @Column(name = "amount_mad", nullable = false, precision = 12, scale = 2)
    private BigDecimal amountMad;

    @Column(name = "currency", nullable = false, length = 8)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 32)
    private PaymentMethod method;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 40)
    private PaymentStatus status;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 128)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(name = "receipt_number", unique = true, length = 64)
    private String receiptNumber;

    @Column(name = "paid_at")
    private OffsetDateTime paidAt;

    @Column(name = "refunded_amount_mad", nullable = false, precision = 12, scale = 2)
    private BigDecimal refundedAmountMad = BigDecimal.ZERO;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected PaymentTransaction() {
    }

    public PaymentTransaction(UUID id, String paymentId, String referenceId, String citizenId,
                              BigDecimal amountMad, String currency, PaymentMethod method,
                              PaymentStatus status, String idempotencyKey, String requestHash,
                              String receiptNumber, OffsetDateTime paidAt, OffsetDateTime createdAt) {
        this.id = id;
        this.paymentId = paymentId;
        this.referenceId = referenceId;
        this.citizenId = citizenId;
        this.amountMad = amountMad;
        this.currency = currency;
        this.method = method;
        this.status = status;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.receiptNumber = receiptNumber;
        this.paidAt = paidAt;
        this.refundedAmountMad = BigDecimal.ZERO.setScale(2);
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public String getPaymentId() { return paymentId; }
    public String getReferenceId() { return referenceId; }
    public String getCitizenId() { return citizenId; }
    public BigDecimal getAmountMad() { return amountMad; }
    public String getCurrency() { return currency; }
    public PaymentMethod getMethod() { return method; }
    public PaymentStatus getStatus() { return status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestHash() { return requestHash; }
    public String getReceiptNumber() { return receiptNumber; }
    public OffsetDateTime getPaidAt() { return paidAt; }
    public BigDecimal getRefundedAmountMad() { return refundedAmountMad; }
    public OffsetDateTime getCreatedAt() { return createdAt; }

    public BigDecimal remainingRefundableMad() {
        return amountMad.subtract(refundedAmountMad);
    }

    public void applyRefund(BigDecimal refundAmountMad) {
        this.refundedAmountMad = this.refundedAmountMad.add(refundAmountMad);
        if (this.refundedAmountMad.compareTo(this.amountMad) >= 0) {
            this.status = PaymentStatus.REFUNDED;
        }
    }
}

