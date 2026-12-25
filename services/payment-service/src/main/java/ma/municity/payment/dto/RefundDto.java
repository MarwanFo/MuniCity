package ma.municity.payment.dto;

import ma.municity.payment.model.PaymentRefund;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record RefundDto(
        UUID refundId,
        String paymentId,
        BigDecimal amountMad,
        String reason,
        String processedBy,
        OffsetDateTime createdAt
) {
    public static RefundDto from(PaymentRefund r) {
        return new RefundDto(
                r.getId(),
                r.getPaymentId(),
                r.getAmountMad(),
                r.getReason(),
                r.getProcessedBy(),
                r.getCreatedAt()
        );
    }
}

