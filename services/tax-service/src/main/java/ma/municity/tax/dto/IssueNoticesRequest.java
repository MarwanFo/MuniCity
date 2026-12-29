package ma.municity.tax.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.UUID;

public record IssueNoticesRequest(
        @Min(2000) @Max(2100) int fiscalYear,
        UUID assetId
) {
}

