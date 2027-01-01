package ma.municity.tax.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.municity.tax.model.TaxAsset.AssetType;

import java.math.BigDecimal;

public record CreateTaxAssetRequest(
        @NotBlank @Size(max = 128) String citizenId,
        @NotBlank @Size(max = 128) String householdId,
        @NotNull AssetType assetType,
        @NotBlank @Size(max = 200) String label,
        @NotNull @DecimalMin("1.00") BigDecimal taxBaseMad,
        @NotNull @DecimalMin("0.10") @DecimalMax("100.00") BigDecimal ratePercent
) {
}

