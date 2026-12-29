package ma.municity.payment.dto;

import ma.municity.payment.model.FeeAssessment;
import ma.municity.payment.model.FeeAssessment.AssessmentStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record FeeAssessmentDto(
        UUID id,
        String referenceId,
        String citizenId,
        String householdId,
        int fiscalYear,
        BigDecimal baseAmountMad,
        BigDecimal exemptionAppliedMad,
        BigDecimal netAmountMad,
        String registryCategory,
        AssessmentStatus status,
        int recalcAttempts,
        OffsetDateTime updatedAt
) {
    public static FeeAssessmentDto from(FeeAssessment fa) {
        return new FeeAssessmentDto(
                fa.getId(),
                fa.getReferenceId(),
                fa.getCitizenId(),
                fa.getHouseholdId(),
                fa.getFiscalYear(),
                fa.getBaseAmountMad(),
                fa.getExemptionAppliedMad(),
                fa.getNetAmountMad(),
                fa.getRegistryCategory(),
                fa.getStatus(),
                fa.getRecalcAttempts(),
                fa.getUpdatedAt()
        );
    }
}

