package ma.municity.tax.dto;

import java.time.LocalDate;
import java.util.List;

public record TaxPenaltyRunResult(
        LocalDate asOfDate,
        int updatedNoticesCount,
        int remindersPublishedCount,
        List<TaxNoticeDto> updatedNotices
) {
}

