package ma.municity.tax.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "tax_reminder_event",
        uniqueConstraints = @UniqueConstraint(name = "uq_tax_reminder_notice_month", columnNames = {"notice_id", "months_overdue"})
)
public class TaxReminderEvent {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "notice_id", nullable = false, updatable = false)
    private UUID noticeId;

    @Column(name = "citizen_id", nullable = false, length = 128, updatable = false)
    private String citizenId;

    @Column(name = "months_overdue", nullable = false, updatable = false)
    private int monthsOverdue;

    @Column(name = "penalty_amount_mad", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal penaltyAmountMad;

    @Column(name = "total_amount_mad", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal totalAmountMad;

    @Column(name = "correlation_id", nullable = false, length = 128, updatable = false)
    private String correlationId;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private OffsetDateTime sentAt;

    protected TaxReminderEvent() {
    }

    public TaxReminderEvent(UUID id, UUID noticeId, String citizenId, int monthsOverdue,
                            BigDecimal penaltyAmountMad, BigDecimal totalAmountMad,
                            String correlationId, OffsetDateTime sentAt) {
        this.id = id;
        this.noticeId = noticeId;
        this.citizenId = citizenId;
        this.monthsOverdue = monthsOverdue;
        this.penaltyAmountMad = penaltyAmountMad;
        this.totalAmountMad = totalAmountMad;
        this.correlationId = correlationId;
        this.sentAt = sentAt;
    }

    public UUID getId() { return id; }
    public UUID getNoticeId() { return noticeId; }
    public String getCitizenId() { return citizenId; }
    public int getMonthsOverdue() { return monthsOverdue; }
    public BigDecimal getPenaltyAmountMad() { return penaltyAmountMad; }
    public BigDecimal getTotalAmountMad() { return totalAmountMad; }
    public String getCorrelationId() { return correlationId; }
    public OffsetDateTime getSentAt() { return sentAt; }
}

