package ma.municity.tax.dto;

import java.util.List;

public record IssueNoticesResponse(
        int fiscalYear,
        int createdCount,
        int existingCount,
        List<TaxNoticeDto> notices
) {
}

