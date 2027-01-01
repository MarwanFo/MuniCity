package ma.municity.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CalculateExemptionRequest(
        @NotBlank @Size(max = 128) String referenceId,
        @NotBlank @Size(max = 128) String citizenId,
        @NotBlank @Size(max = 128) String householdId,
        @Min(2000) @Max(2100) int fiscalYear,
        @NotNull @DecimalMin("1.00") BigDecimal baseAmountMad
) {
}

