package ma.municity.notification.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "cancelled_appointment")
public class CancelledAppointment {

    @Id
    @Column(name = "appointment_id", nullable = false, length = 128)
    private String appointmentId;

    @Column(name = "cancelled_event_id", nullable = false)
    private UUID cancelledEventId;

    @Column(name = "reason_code", nullable = false, length = 64)
    private String reasonCode;

    @Column(name = "cancelled_at", nullable = false)
    private OffsetDateTime cancelledAt;

    protected CancelledAppointment() {
    }

    public CancelledAppointment(String appointmentId, UUID cancelledEventId,
                                String reasonCode, OffsetDateTime cancelledAt) {
        this.appointmentId = appointmentId;
        this.cancelledEventId = cancelledEventId;
        this.reasonCode = reasonCode;
        this.cancelledAt = cancelledAt;
    }

    public String getAppointmentId() { return appointmentId; }
    public UUID getCancelledEventId() { return cancelledEventId; }
    public String getReasonCode() { return reasonCode; }
    public OffsetDateTime getCancelledAt() { return cancelledAt; }
}

