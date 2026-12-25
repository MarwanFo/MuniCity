package ma.municity.tax.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Calcul officiel des majorations de retard (RM-04) :
 * - À l'échéance ou avant (asOfDate <= dueDate) : 0,00 MAD.
 * - Dès le dépassement d'échéance (asOfDate > dueDate) : 10 % initial + 0,5 % par mois complet de retard.
 * - Blocage d'autorisation commerciale : strictement au-delà de 12 mois (asOfDate > dueDate.plusMonths(12)).
 */
public final class TaxPenaltyCalculator {

    private static final BigDecimal INITIAL_RATE = new BigDecimal("0.10");
    private static final BigDecimal MONTHLY_RATE = new BigDecimal("0.005");

    public record PenaltyBreakdown(int completedMonthsOverdue, BigDecimal penaltyMad, BigDecimal totalMad) {
    }

    private TaxPenaltyCalculator() {
    }

    public static PenaltyBreakdown calculate(BigDecimal principalMad, LocalDate dueDate, LocalDate asOfDate) {
        if (!asOfDate.isAfter(dueDate)) {
            BigDecimal zero = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            return new PenaltyBreakdown(0, zero, principalMad.setScale(2, RoundingMode.HALF_UP));
        }
        int completedMonths = (int) Math.max(0L, ChronoUnit.MONTHS.between(dueDate, asOfDate));
        BigDecimal totalRate = INITIAL_RATE.add(MONTHLY_RATE.multiply(BigDecimal.valueOf(completedMonths)));
        BigDecimal penalty = principalMad.multiply(totalRate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = principalMad.add(penalty).setScale(2, RoundingMode.HALF_UP);
        return new PenaltyBreakdown(completedMonths, penalty, total);
    }

    public static boolean blocksCommercialAuthorization(LocalDate dueDate, LocalDate asOfDate) {
        return asOfDate.isAfter(dueDate.plusMonths(12));
    }
}

