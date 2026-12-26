package ma.municity.tax.dto;

import ma.municity.tax.model.TaxReminderEvent;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record TaxpayerHistoryDto(
        String citizenId,
        TaxEligibilityDto eligibility,
        List<TaxAssetDto> assets,
        List<TaxNoticeDto> notices,
        List<ReminderSummary> reminders
) {
    public record ReminderSummary(
            UUID eventId,
            UUID noticeId,
            int monthsOverdue,
            BigDecimal penaltyAmountMad,
            BigDecimal totalAmountMad,
            OffsetDateTime sentAt
    ) {
        public static ReminderSummary from(TaxReminderEvent ev) {
            return new ReminderSummary(
                    ev.getId(),
                    ev.getNoticeId(),
                    ev.getMonthsOverdue(),
                    ev.getPenaltyAmountMad(),
                    ev.getTotalAmountMad(),
                    ev.getSentAt()
            );
        }
    }
}

