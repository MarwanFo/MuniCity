package ma.municity.payment.dto;

public record ApiErrorDto(
        String timestamp,
        int status,
        String error,
        String message,
        String correlationId,
        String path
) {
}

