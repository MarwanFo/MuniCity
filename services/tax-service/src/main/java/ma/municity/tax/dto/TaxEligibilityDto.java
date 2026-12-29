package ma.municity.tax.dto;

import java.time.OffsetDateTime;

public record TaxEligibilityDto(
        String citizenId,
        boolean eligible,
        String reason,
        OffsetDateTime checkedAt
) {
}

