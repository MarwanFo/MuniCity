CREATE TABLE user_notification (
    id          UUID PRIMARY KEY,
    event_id    UUID NOT NULL UNIQUE,
    citizen_id  VARCHAR(128) NOT NULL,
    event_type  VARCHAR(64) NOT NULL,
    subject     VARCHAR(255) NOT NULL,
    body_text   VARCHAR(1000) NOT NULL,
    read_flag   BOOLEAN NOT NULL DEFAULT FALSE,
    read_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_user_notification_citizen_created ON user_notification (citizen_id, created_at DESC);
CREATE INDEX idx_user_notification_unread ON user_notification (citizen_id, read_flag);

