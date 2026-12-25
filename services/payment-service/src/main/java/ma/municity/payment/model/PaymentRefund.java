package ma.municity.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "payment_refund")
public class PaymentRefund {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "payment_id", nullable = false, length = 64)
    private String paymentId;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 128)
    private String idempotencyKey;

    @Column(name = "amount_mad", nullable = false, precision = 12, scale = 2)
    private BigDecimal amountMad;

    @Column(name = "reason", nullable = false, length = 255)
    private String reason;

    @Column(name = "processed_by", nullable = false, length = 128)
    private String processedBy;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected PaymentRefund() {
    }

    public PaymentRefund(UUID id, String paymentId, String idempotencyKey,
                         BigDecimal amountMad, String reason, String processedBy,
                         OffsetDateTime createdAt) {
        this.id = id;
        this.paymentId = paymentId;
        this.idempotencyKey = idempotencyKey;
        this.amountMad = amountMad;
        this.reason = reason;
        this.processedBy = processedBy;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public String getPaymentId() { return paymentId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public BigDecimal getAmountMad() { return amountMad; }
    public String getReason() { return reason; }
    public String getProcessedBy() { return processedBy; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}

