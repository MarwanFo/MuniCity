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
@Table(name = "fee_assessment")
public class FeeAssessment {

    public enum AssessmentStatus {
        CALCULATED,
        EN_ATTENTE_REGISTRE_NATIONAL,
        PAID
    }

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "reference_id", nullable = false, unique = true, length = 128)
    private String referenceId;

    @Column(name = "citizen_id", nullable = false, length = 128)
    private String citizenId;

    @Column(name = "household_id", nullable = false, length = 128)
    private String householdId;

    @Column(name = "fiscal_year", nullable = false)
    private int fiscalYear;

    @Column(name = "base_amount_mad", nullable = false, precision = 12, scale = 2)
    private BigDecimal baseAmountMad;

    @Column(name = "exemption_applied_mad", nullable = false, precision = 12, scale = 2)
    private BigDecimal exemptionAppliedMad;

    @Column(name = "net_amount_mad", nullable = false, precision = 12, scale = 2)
    private BigDecimal netAmountMad;

    @Column(name = "registry_category", length = 64)
    private String registryCategory;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 40)
    private AssessmentStatus status;

    @Column(name = "recalc_attempts", nullable = false)
    private int recalcAttempts;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected FeeAssessment() {
    }

    public FeeAssessment(UUID id, String referenceId, String citizenId, String householdId,
                         int fiscalYear, BigDecimal baseAmountMad, BigDecimal exemptionAppliedMad,
                         BigDecimal netAmountMad, String registryCategory,
                         AssessmentStatus status, OffsetDateTime now) {
        this.id = id;
        this.referenceId = referenceId;
        this.citizenId = citizenId;
        this.householdId = householdId;
        this.fiscalYear = fiscalYear;
        this.baseAmountMad = baseAmountMad;
        this.exemptionAppliedMad = exemptionAppliedMad;
        this.netAmountMad = netAmountMad;
        this.registryCategory = registryCategory;
        this.status = status;
        this.recalcAttempts = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public String getReferenceId() { return referenceId; }
    public String getCitizenId() { return citizenId; }
    public String getHouseholdId() { return householdId; }
    public int getFiscalYear() { return fiscalYear; }
    public BigDecimal getBaseAmountMad() { return baseAmountMad; }
    public BigDecimal getExemptionAppliedMad() { return exemptionAppliedMad; }
    public BigDecimal getNetAmountMad() { return netAmountMad; }
    public String getRegistryCategory() { return registryCategory; }
    public AssessmentStatus getStatus() { return status; }
    public int getRecalcAttempts() { return recalcAttempts; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }

    public void applyCalculated(BigDecimal exemptionAppliedMad, BigDecimal netAmountMad,
                                String registryCategory, OffsetDateTime now) {
        this.exemptionAppliedMad = exemptionAppliedMad;
        this.netAmountMad = netAmountMad;
        this.registryCategory = registryCategory;
        this.status = AssessmentStatus.CALCULATED;
        this.updatedAt = now;
    }

    public void incrementRecalcAttempt(OffsetDateTime now) {
        this.recalcAttempts += 1;
        this.updatedAt = now;
    }
}

