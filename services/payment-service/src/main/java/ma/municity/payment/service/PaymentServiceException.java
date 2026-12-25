package ma.municity.payment.service;

import org.springframework.http.HttpStatus;

public class PaymentServiceException extends RuntimeException {
    private final HttpStatus status;
    private final String errorCode;

    public PaymentServiceException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }
}

