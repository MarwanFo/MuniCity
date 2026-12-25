package ma.municity.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.municity.payment.model.PaymentTransaction.PaymentMethod;

public record CreatePaymentRequest(
        @NotBlank @Size(max = 128) String referenceId,
        @NotBlank @Size(max = 128) String citizenId,
        @NotNull PaymentMethod method,
        @NotBlank @Pattern(regexp = "MAD") String currency
) {
}

