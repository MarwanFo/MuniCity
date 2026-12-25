package ma.municity.tax.dto;

import ma.municity.tax.model.TaxNotice;
import ma.municity.tax.model.TaxNotice.NoticeStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TaxNoticeDto(
        UUID id,
        String reference,
        UUID assetId,
        String citizenId,
        String householdId,
        int fiscalYear,
        BigDecimal principalAmountMad,
        BigDecimal penaltyAmountMad,
        BigDecimal totalAmountMad,
        LocalDate dueDate,
        NoticeStatus status,
        OffsetDateTime issuedAt,
        OffsetDateTime paidAt
) {
    public static TaxNoticeDto from(TaxNotice notice) {
        return new TaxNoticeDto(
                notice.getId(),
                notice.getReference(),
                notice.getAssetId(),
                notice.getCitizenId(),
                notice.getHouseholdId(),
                notice.getFiscalYear(),
                notice.getPrincipalAmountMad(),
                notice.getPenaltyAmountMad(),
                notice.getTotalAmountMad(),
                notice.getDueDate(),
                notice.getStatus(),
                notice.getIssuedAt(),
                notice.getPaidAt()
        );
    }
}

