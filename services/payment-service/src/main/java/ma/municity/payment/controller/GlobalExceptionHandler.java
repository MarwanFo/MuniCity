package ma.municity.payment.controller;

import jakarta.servlet.http.HttpServletRequest;
import ma.municity.payment.dto.ApiErrorDto;
import ma.municity.payment.service.PaymentServiceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");

    @ExceptionHandler(PaymentServiceException.class)
    public ResponseEntity<ApiErrorDto> handlePaymentException(PaymentServiceException ex, HttpServletRequest request) {
        return build(ex.getStatus(), ex.getErrorCode(), ex.getMessage(), request);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiErrorDto> handleMissingHeader(MissingRequestHeaderException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                "En-tête obligatoire manquant : " + ex.getHeaderName(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorDto> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                msg.isBlank() ? "Données de paiement invalides." : msg, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorDto> handleUnexpected(Exception ex, HttpServletRequest request) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "Erreur interne du service de paiement.", request);
    }

    private static ResponseEntity<ApiErrorDto> build(HttpStatus status, String code, String message, HttpServletRequest req) {
        String cid = req.getHeader("X-Correlation-ID");
        if (cid == null || cid.isBlank()) {
            cid = "unknown";
        }
        ApiErrorDto dto = new ApiErrorDto(
                OffsetDateTime.now(CASABLANCA).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                status.value(),
                code,
                message,
                cid,
                req.getRequestURI()
        );
        return ResponseEntity.status(status).body(dto);
    }
}

