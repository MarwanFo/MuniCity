package ma.municity.notification.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "notification_job")
public class NotificationJob {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "event_id", nullable = false, unique = true, updatable = false)
    private UUID eventId;

    @Column(name = "citizen_id", nullable = false, length = 128)
    private String citizenId;

    @Column(name = "recipient_email", nullable = false, length = 255)
    private String recipientEmail;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "correlation_id", nullable = false, length = 128)
    private String correlationId;

    @Column(name = "payload_json", nullable = false, columnDefinition = "jsonb")
    private String payloadJson;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected NotificationJob() {
    }

    public NotificationJob(UUID id, UUID eventId, String citizenId, String recipientEmail,
                           String eventType, String correlationId, String payloadJson,
                           OffsetDateTime now) {
        this.id = id;
        this.eventId = eventId;
        this.citizenId = citizenId;
        this.recipientEmail = recipientEmail;
        this.eventType = eventType;
        this.correlationId = correlationId;
        this.payloadJson = payloadJson;
        this.status = "PENDING";
        this.attempts = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getEventId() { return eventId; }
    public String getCitizenId() { return citizenId; }
    public String getRecipientEmail() { return recipientEmail; }
    public String getEventType() { return eventType; }
    public String getCorrelationId() { return correlationId; }
    public String getPayloadJson() { return payloadJson; }
    public String getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public String getLastError() { return lastError; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }

    public boolean isSent() {
        return "SENT".equals(this.status);
    }

    public int nextAttemptNumber() {
        return this.attempts + 1;
    }

    public void markSent(OffsetDateTime now) {
        this.attempts += 1;
        this.status = "SENT";
        this.lastError = null;
        this.updatedAt = now;
    }

    public void recordFailure(String errorSummary, int maxAttempts, OffsetDateTime now) {
        this.attempts += 1;
        this.status = this.attempts >= maxAttempts ? "FAILED" : "PENDING";
        if (errorSummary == null) {
            this.lastError = null;
        } else {
            this.lastError = errorSummary.length() > 500
                    ? errorSummary.substring(0, 500)
                    : errorSummary;
        }
        this.updatedAt = now;
    }
}

