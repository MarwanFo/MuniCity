package ma.municity.tax.model;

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
@Table(name = "tax_asset")
public class TaxAsset {

    public enum AssetType {
        PROPERTY,
        COMMERCIAL_ACTIVITY,
        SIGNAGE
    }

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "reference", nullable = false, unique = true, length = 64)
    private String reference;

    @Column(name = "citizen_id", nullable = false, length = 128)
    private String citizenId;

    @Column(name = "household_id", nullable = false, length = 128)
    private String householdId;

    @Enumerated(EnumType.STRING)
    @Column(name = "asset_type", nullable = false, length = 32)
    private AssetType assetType;

    @Column(name = "label", nullable = false, length = 200)
    private String label;

    @Column(name = "tax_base_mad", nullable = false, precision = 12, scale = 2)
    private BigDecimal taxBaseMad;

    @Column(name = "rate_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal ratePercent;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected TaxAsset() {
    }

    public TaxAsset(UUID id, String reference, String citizenId, String householdId,
                    AssetType assetType, String label, BigDecimal taxBaseMad,
                    BigDecimal ratePercent, boolean active, OffsetDateTime createdAt) {
        this.id = id;
        this.reference = reference;
        this.citizenId = citizenId;
        this.householdId = householdId;
        this.assetType = assetType;
        this.label = label;
        this.taxBaseMad = taxBaseMad;
        this.ratePercent = ratePercent;
        this.active = active;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public String getReference() { return reference; }
    public String getCitizenId() { return citizenId; }
    public String getHouseholdId() { return householdId; }
    public AssetType getAssetType() { return assetType; }
    public String getLabel() { return label; }
    public BigDecimal getTaxBaseMad() { return taxBaseMad; }
    public BigDecimal getRatePercent() { return ratePercent; }
    public boolean isActive() { return active; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}

