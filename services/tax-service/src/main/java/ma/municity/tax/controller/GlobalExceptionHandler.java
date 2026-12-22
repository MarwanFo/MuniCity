package ma.municity.tax.controller;

import jakarta.servlet.http.HttpServletRequest;
import ma.municity.tax.dto.ApiErrorDto;
import ma.municity.tax.service.TaxServiceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");

    @ExceptionHandler(TaxServiceException.class)
    public ResponseEntity<ApiErrorDto> handleTaxException(TaxServiceException ex, HttpServletRequest request) {
        return build(ex.getStatus(), ex.getErrorCode(), ex.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorDto> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                msg.isBlank() ? "Données invalides." : msg, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorDto> handleUnexpected(Exception ex, HttpServletRequest request) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "Erreur interne du service fiscal.", request);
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

