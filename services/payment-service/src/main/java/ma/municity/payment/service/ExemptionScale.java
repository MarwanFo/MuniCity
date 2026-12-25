package ma.municity.payment.service;

import ma.municity.payment.soap.HouseholdSituation;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Barème provisoire d'exonération (données de test documentées pour F-23 / RM-03) :
 * - SOCIAL_AID : 50 %
 * - DISABILITY : 40 %
 * - LOW_INCOME : 25 %
 * - STANDARD / UNKNOWN : 0 %
 */
public final class ExemptionScale {

    private static final BigDecimal RATE_SOCIAL_AID = new BigDecimal("0.50");
    private static final BigDecimal RATE_DISABILITY = new BigDecimal("0.40");
    private static final BigDecimal RATE_LOW_INCOME = new BigDecimal("0.25");

    private ExemptionScale() {
    }

    public static BigDecimal rateFor(HouseholdSituation situation) {
        if (situation == null || !situation.isFound() || !situation.isExemptionEligible()) {
            return BigDecimal.ZERO;
        }
        String category = situation.getCategory();
        if (category == null) {
            return BigDecimal.ZERO;
        }
        return switch (category.trim().toUpperCase()) {
            case "SOCIAL_AID" -> RATE_SOCIAL_AID;
            case "DISABILITY" -> RATE_DISABILITY;
            case "LOW_INCOME" -> RATE_LOW_INCOME;
            default -> BigDecimal.ZERO;
        };
    }

    public static BigDecimal computeRawExemption(BigDecimal baseAmountMad, HouseholdSituation situation) {
        return baseAmountMad.multiply(rateFor(situation)).setScale(2, RoundingMode.HALF_UP);
    }
}

