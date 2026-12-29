package ma.municity.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

public record DailyReconciliationDto(
        LocalDate date,
        int paymentsCount,
        int refundsCount,
        BigDecimal totalCollectedMad,
        BigDecimal totalRefundedMad,
        BigDecimal netBalanceMad,
        Map<String, BigDecimal> collectedByMethodMad
) {
}

