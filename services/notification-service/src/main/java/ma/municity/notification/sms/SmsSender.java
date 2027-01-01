package ma.municity.notification.sms;

public interface SmsSender {
    void send(String citizenId, String messageText, String correlationId);
}

