package ma.municity.notification.email;

public class EmailDeliveryException extends RuntimeException {
    private final String errorCode;

    public EmailDeliveryException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public EmailDeliveryException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}

