package ma.municity.tax.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "tax_notice",
        uniqueConstraints = @UniqueConstraint(name = "uq_tax_notice_asset_year", columnNames = {"asset_id", "fiscal_year"})
)
public class TaxNotice {

    public enum NoticeStatus {
        TO_PAY,
        OVERDUE,
        PAID,
        CANCELLED
    }

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "reference", nullable = false, unique = true, length = 64)
    private String reference;

    @Column(name = "asset_id", nullable = false)
    private UUID assetId;

    @Column(name = "citizen_id", nullable = false, length = 128)
    private String citizenId;

    @Column(name = "household_id", nullable = false, length = 128)
    private String householdId;

    @Column(name = "fiscal_year", nullable = false)
    private int fiscalYear;

    @Column(name = "principal_amount_mad", nullable = false, precision = 12, scale = 2)
    private BigDecimal principalAmountMad;

    @Column(name = "penalty_amount_mad", nullable = false, precision = 12, scale = 2)
    private BigDecimal penaltyAmountMad;

    @Column(name = "total_amount_mad", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmountMad;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private NoticeStatus status;

    @Column(name = "issued_at", nullable = false)
    private OffsetDateTime issuedAt;

    @Column(name = "paid_at")
    private OffsetDateTime paidAt;

    @Column(name = "last_reminder_months")
    private Integer lastReminderMonths;

    @Column(name = "last_reminder_sent_at")
    private OffsetDateTime lastReminderSentAt;

    protected TaxNotice() {
    }

    public TaxNotice(UUID id, String reference, UUID assetId, String citizenId, String householdId,
                     int fiscalYear, BigDecimal principalAmountMad, BigDecimal penaltyAmountMad,
                     BigDecimal totalAmountMad, LocalDate dueDate, NoticeStatus status,
                     OffsetDateTime issuedAt) {
        this.id = id;
        this.reference = reference;
        this.assetId = assetId;
        this.citizenId = citizenId;
        this.householdId = householdId;
        this.fiscalYear = fiscalYear;
        this.principalAmountMad = principalAmountMad;
        this.penaltyAmountMad = penaltyAmountMad;
        this.totalAmountMad = totalAmountMad;
        this.dueDate = dueDate;
        this.status = status;
        this.issuedAt = issuedAt;
    }

    public UUID getId() { return id; }
    public String getReference() { return reference; }
    public UUID getAssetId() { return assetId; }
    public String getCitizenId() { return citizenId; }
    public String getHouseholdId() { return householdId; }
    public int getFiscalYear() { return fiscalYear; }
    public BigDecimal getPrincipalAmountMad() { return principalAmountMad; }
    public BigDecimal getPenaltyAmountMad() { return penaltyAmountMad; }
    public BigDecimal getTotalAmountMad() { return totalAmountMad; }
    public LocalDate getDueDate() { return dueDate; }
    public NoticeStatus getStatus() { return status; }
    public OffsetDateTime getIssuedAt() { return issuedAt; }
    public OffsetDateTime getPaidAt() { return paidAt; }
    public Integer getLastReminderMonths() { return lastReminderMonths; }
    public OffsetDateTime getLastReminderSentAt() { return lastReminderSentAt; }

    public void applyOverduePenalty(BigDecimal penaltyMad, BigDecimal totalMad) {
        if (this.status == NoticeStatus.PAID || this.status == NoticeStatus.CANCELLED) {
            return;
        }
        this.status = NoticeStatus.OVERDUE;
        this.penaltyAmountMad = penaltyMad;
        this.totalAmountMad = totalMad;
    }

    public void markReminderSent(int monthsOverdue, OffsetDateTime sentAt) {
        this.lastReminderMonths = monthsOverdue;
        this.lastReminderSentAt = sentAt;
    }

    public void markPaid(OffsetDateTime paidAt) {
        this.status = NoticeStatus.PAID;
        this.paidAt = paidAt;
    }
}

