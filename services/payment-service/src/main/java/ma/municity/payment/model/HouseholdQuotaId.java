package ma.municity.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class HouseholdQuotaId implements Serializable {

    @Column(name = "household_id", nullable = false, length = 128)
    private String householdId;

    @Column(name = "fiscal_year", nullable = false)
    private int fiscalYear;

    protected HouseholdQuotaId() {
    }

    public HouseholdQuotaId(String householdId, int fiscalYear) {
        this.householdId = householdId;
        this.fiscalYear = fiscalYear;
    }

    public String getHouseholdId() { return householdId; }
    public int getFiscalYear() { return fiscalYear; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof HouseholdQuotaId that)) return false;
        return fiscalYear == that.fiscalYear && Objects.equals(householdId, that.householdId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(householdId, fiscalYear);
    }
}

