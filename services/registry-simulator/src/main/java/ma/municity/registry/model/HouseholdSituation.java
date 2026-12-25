package ma.municity.registry.model;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlType;

import java.math.BigDecimal;

@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(name = "HouseholdSituation")
public class HouseholdSituation {

    private boolean found;
    private String householdId;
    private String category;
    private BigDecimal annualIncomeMad;
    private int dependentsCount;
    private boolean exemptionEligible;

    public HouseholdSituation() {
    }

    public HouseholdSituation(boolean found, String householdId, String category,
                              BigDecimal annualIncomeMad, int dependentsCount,
                              boolean exemptionEligible) {
        this.found = found;
        this.householdId = householdId;
        this.category = category;
        this.annualIncomeMad = annualIncomeMad;
        this.dependentsCount = dependentsCount;
        this.exemptionEligible = exemptionEligible;
    }

    public boolean isFound() { return found; }
    public void setFound(boolean found) { this.found = found; }
    public String getHouseholdId() { return householdId; }
    public void setHouseholdId(String householdId) { this.householdId = householdId; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public BigDecimal getAnnualIncomeMad() { return annualIncomeMad; }
    public void setAnnualIncomeMad(BigDecimal annualIncomeMad) { this.annualIncomeMad = annualIncomeMad; }
    public int getDependentsCount() { return dependentsCount; }
    public void setDependentsCount(int dependentsCount) { this.dependentsCount = dependentsCount; }
    public boolean isExemptionEligible() { return exemptionEligible; }
    public void setExemptionEligible(boolean exemptionEligible) { this.exemptionEligible = exemptionEligible; }
}

