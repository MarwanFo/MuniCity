package ma.municity.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(name = "household_exemption_quota")
public class HouseholdExemptionQuota {

    @EmbeddedId
    private HouseholdQuotaId id;

    @Column(name = "annual_cap_mad", nullable = false, precision = 12, scale = 2)
    private BigDecimal annualCapMad;

    @Column(name = "used_exemption_mad", nullable = false, precision = 12, scale = 2)
    private BigDecimal usedExemptionMad;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected HouseholdExemptionQuota() {
    }

    public HouseholdExemptionQuota(HouseholdQuotaId id, BigDecimal annualCapMad) {
        this.id = id;
        this.annualCapMad = annualCapMad.setScale(2, RoundingMode.HALF_UP);
        this.usedExemptionMad = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    public HouseholdQuotaId getId() { return id; }
    public BigDecimal getAnnualCapMad() { return annualCapMad; }
    public BigDecimal getUsedExemptionMad() { return usedExemptionMad; }

    public BigDecimal remainingCapMad() {
        BigDecimal rem = annualCapMad.subtract(usedExemptionMad);
        return rem.signum() > 0 ? rem.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal consumeUpToRemaining(BigDecimal requestedExemptionMad) {
        BigDecimal remaining = remainingCapMad();
        BigDecimal applied = requestedExemptionMad.min(remaining).setScale(2, RoundingMode.HALF_UP);
        this.usedExemptionMad = this.usedExemptionMad.add(applied).setScale(2, RoundingMode.HALF_UP);
        return applied;
    }
}

