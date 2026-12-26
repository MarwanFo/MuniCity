ALTER TABLE tax_notice ADD COLUMN last_reminder_months INT;
ALTER TABLE tax_notice ADD COLUMN last_reminder_sent_at TIMESTAMP WITH TIME ZONE;

CREATE TABLE tax_reminder_event (
    id                 UUID PRIMARY KEY,
    notice_id          UUID NOT NULL REFERENCES tax_notice(id),
    citizen_id         VARCHAR(128) NOT NULL,
    months_overdue     INT NOT NULL CHECK (months_overdue >= 0),
    penalty_amount_mad NUMERIC(12, 2) NOT NULL,
    total_amount_mad   NUMERIC(12, 2) NOT NULL,
    correlation_id     VARCHAR(128) NOT NULL,
    sent_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_tax_reminder_notice_month UNIQUE (notice_id, months_overdue)
);

CREATE INDEX idx_tax_reminder_citizen ON tax_reminder_event (citizen_id, sent_at DESC);

