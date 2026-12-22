package ma.municity.notification.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "delivery_attempt")
public class DeliveryAttempt {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "job_id", nullable = false, updatable = false)
    private UUID jobId;

    @Column(name = "channel", nullable = false, length = 16, updatable = false)
    private String channel;

    @Column(name = "attempt_number", nullable = false, updatable = false)
    private int attemptNumber;

    @Column(name = "status", nullable = false, length = 16, updatable = false)
    private String status;

    @Column(name = "error_code", length = 64, updatable = false)
    private String errorCode;

    @Column(name = "error_message", length = 500, updatable = false)
    private String errorMessage;

    @Column(name = "attempted_at", nullable = false, updatable = false)
    private OffsetDateTime attemptedAt;

    protected DeliveryAttempt() {
    }

    public DeliveryAttempt(UUID id, UUID jobId, String channel, int attemptNumber,
                           String status, String errorCode, String errorMessage,
                           OffsetDateTime attemptedAt) {
        this.id = id;
        this.jobId = jobId;
        this.channel = channel;
        this.attemptNumber = attemptNumber;
        this.status = status;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.attemptedAt = attemptedAt;
    }

    public UUID getId() { return id; }
    public UUID getJobId() { return jobId; }
    public String getChannel() { return channel; }
    public int getAttemptNumber() { return attemptNumber; }
    public String getStatus() { return status; }
    public String getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
    public OffsetDateTime getAttemptedAt() { return attemptedAt; }
}

