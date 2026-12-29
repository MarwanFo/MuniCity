package ma.municity.payment.dto;

import ma.municity.payment.model.PaymentTransaction;
import ma.municity.payment.model.PaymentTransaction.PaymentMethod;
import ma.municity.payment.model.PaymentTransaction.PaymentStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record PaymentDto(
        String paymentId,
        String referenceId,
        String citizenId,
        BigDecimal amount,
        String currency,
        PaymentMethod method,
        PaymentStatus status,
        String receiptNumber,
        OffsetDateTime paidAt
) {
    public static PaymentDto from(PaymentTransaction tx) {
        return new PaymentDto(
                tx.getPaymentId(),
                tx.getReferenceId(),
                tx.getCitizenId(),
                tx.getAmountMad(),
                tx.getCurrency(),
                tx.getMethod(),
                tx.getStatus(),
                tx.getReceiptNumber(),
                tx.getPaidAt()
        );
    }
}

