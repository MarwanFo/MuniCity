CREATE TABLE received_event (
    event_id        UUID PRIMARY KEY,
    event_type      VARCHAR(64) NOT NULL,
    correlation_id  VARCHAR(128) NOT NULL,
    citizen_id      VARCHAR(128) NOT NULL,
    appointment_id  VARCHAR(128),
    application_id  VARCHAR(128),
    decision_id     VARCHAR(128),
    occurred_at     TIMESTAMPTZ NOT NULL,
    received_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    status          VARCHAR(32) NOT NULL CHECK (status IN ('QUEUED', 'IGNORED_LATE_BOOKING'))
);

CREATE INDEX idx_received_event_citizen ON received_event (citizen_id, occurred_at DESC);
CREATE INDEX idx_received_event_correlation ON received_event (correlation_id);

CREATE TABLE cancelled_appointment (
    appointment_id     VARCHAR(128) PRIMARY KEY,
    cancelled_event_id UUID NOT NULL REFERENCES received_event(event_id),
    reason_code        VARCHAR(64) NOT NULL CHECK (reason_code IN ('UNCONFIRMED', 'CITIZEN_REQUEST', 'ANNEX_CLOSURE')),
    cancelled_at       TIMESTAMPTZ NOT NULL
);

CREATE TABLE notification_job (
    id               UUID PRIMARY KEY,
    event_id         UUID NOT NULL UNIQUE REFERENCES received_event(event_id),
    citizen_id       VARCHAR(128) NOT NULL,
    recipient_email  VARCHAR(255) NOT NULL,
    event_type       VARCHAR(64) NOT NULL,
    correlation_id   VARCHAR(128) NOT NULL,
    payload_json     JSONB NOT NULL,
    status           VARCHAR(32) NOT NULL CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    attempts         INT NOT NULL DEFAULT 0,
    last_error       VARCHAR(500),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_notification_job_status ON notification_job (status, created_at);

