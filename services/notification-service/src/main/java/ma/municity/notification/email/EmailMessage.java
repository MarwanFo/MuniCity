package ma.municity.notification.email;

public record EmailMessage(
        String to,
        String subject,
        String body,
        String correlationId
) {
}

