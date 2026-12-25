CREATE TABLE delivery_attempt (
    id              UUID PRIMARY KEY,
    job_id          UUID NOT NULL REFERENCES notification_job(id),
    channel         VARCHAR(16) NOT NULL CHECK (channel IN ('EMAIL', 'SMS', 'WEBSOCKET')),
    attempt_number  INT NOT NULL CHECK (attempt_number >= 1),
    status          VARCHAR(16) NOT NULL CHECK (status IN ('SENT', 'RETRY', 'FAILED')),
    error_code      VARCHAR(64),
    error_message   VARCHAR(500),
    attempted_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_delivery_attempt_job_channel ON delivery_attempt (job_id, channel, attempt_number);

