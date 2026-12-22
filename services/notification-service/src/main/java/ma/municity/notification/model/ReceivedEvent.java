package ma.municity.notification.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "received_event")
public class ReceivedEvent {

    @Id
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "correlation_id", nullable = false, length = 128)
    private String correlationId;

    @Column(name = "citizen_id", nullable = false, length = 128)
    private String citizenId;

    @Column(name = "appointment_id", length = 128)
    private String appointmentId;

    @Column(name = "application_id", length = 128)
    private String applicationId;

    @Column(name = "decision_id", length = 128)
    private String decisionId;

    @Column(name = "occurred_at", nullable = false)
    private OffsetDateTime occurredAt;

    @Column(name = "received_at", nullable = false)
    private OffsetDateTime receivedAt;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    protected ReceivedEvent() {
    }

    public ReceivedEvent(UUID eventId, String eventType, String correlationId, String citizenId,
                         String appointmentId, String applicationId, String decisionId,
                         OffsetDateTime occurredAt, OffsetDateTime receivedAt, String status) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.correlationId = correlationId;
        this.citizenId = citizenId;
        this.appointmentId = appointmentId;
        this.applicationId = applicationId;
        this.decisionId = decisionId;
        this.occurredAt = occurredAt;
        this.receivedAt = receivedAt;
        this.status = status;
    }

    public UUID getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public String getCorrelationId() { return correlationId; }
    public String getCitizenId() { return citizenId; }
    public String getAppointmentId() { return appointmentId; }
    public String getApplicationId() { return applicationId; }
    public String getDecisionId() { return decisionId; }
    public OffsetDateTime getOccurredAt() { return occurredAt; }
    public OffsetDateTime getReceivedAt() { return receivedAt; }
    public String getStatus() { return status; }
}

