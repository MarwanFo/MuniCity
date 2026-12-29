package ma.municity.tax.dto;

import ma.municity.tax.model.TaxAsset;
import ma.municity.tax.model.TaxAsset.AssetType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TaxAssetDto(
        UUID id,
        String reference,
        String citizenId,
        String householdId,
        AssetType assetType,
        String label,
        BigDecimal taxBaseMad,
        BigDecimal ratePercent,
        boolean active,
        OffsetDateTime createdAt
) {
    public static TaxAssetDto from(TaxAsset asset) {
        return new TaxAssetDto(
                asset.getId(),
                asset.getReference(),
                asset.getCitizenId(),
                asset.getHouseholdId(),
                asset.getAssetType(),
                asset.getLabel(),
                asset.getTaxBaseMad(),
                asset.getRatePercent(),
                asset.isActive(),
                asset.getCreatedAt()
        );
    }
}

