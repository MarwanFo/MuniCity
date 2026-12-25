package ma.municity.notification.event;

import java.time.OffsetDateTime;
import java.util.UUID;

public record DomainEvent(
        int version,
        String type,
        UUID eventId,
        OffsetDateTime occurredAt,
        String correlationId,
        String citizenId,
        String recipientEmail,
        String appointmentId,
        String annexId,
        OffsetDateTime startsAt,
        String reasonCode,
        String applicationId,
        String decisionId,
        String outcome,
        String rawJson
) {
    public boolean isAppointmentBooked() {
        return "AppointmentBooked".equals(type);
    }

    public boolean isAppointmentCancelled() {
        return "AppointmentCancelled".equals(type);
    }

    public boolean isDecisionIssued() {
        return "DecisionIssued".equals(type);
    }
}

