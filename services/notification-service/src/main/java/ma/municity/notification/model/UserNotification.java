package ma.municity.notification.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "user_notification")
public class UserNotification {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "event_id", nullable = false, unique = true, updatable = false)
    private UUID eventId;

    @Column(name = "citizen_id", nullable = false, length = 128)
    private String citizenId;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "subject", nullable = false, length = 255)
    private String subject;

    @Column(name = "body_text", nullable = false, length = 1000)
    private String bodyText;

    @Column(name = "read_flag", nullable = false)
    private boolean read;

    @Column(name = "read_at")
    private OffsetDateTime readAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected UserNotification() {
    }

    public UserNotification(UUID id, UUID eventId, String citizenId, String eventType,
                            String subject, String bodyText, OffsetDateTime createdAt) {
        this.id = id;
        this.eventId = eventId;
        this.citizenId = citizenId;
        this.eventType = eventType;
        this.subject = subject;
        this.bodyText = bodyText;
        this.read = false;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getEventId() { return eventId; }
    public String getCitizenId() { return citizenId; }
    public String getEventType() { return eventType; }
    public String getSubject() { return subject; }
    public String getBodyText() { return bodyText; }
    public boolean isRead() { return read; }
    public OffsetDateTime getReadAt() { return readAt; }
    public OffsetDateTime getCreatedAt() { return createdAt; }

    public void markRead(OffsetDateTime readAt) {
        if (!this.read) {
            this.read = true;
            this.readAt = readAt;
        }
    }
}

