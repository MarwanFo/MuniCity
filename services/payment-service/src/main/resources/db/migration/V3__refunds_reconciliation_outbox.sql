ALTER TABLE payment_transaction ADD COLUMN refunded_amount_mad NUMERIC(12, 2) NOT NULL DEFAULT 0.00;

CREATE TABLE payment_refund (
    id              UUID PRIMARY KEY,
    payment_id      VARCHAR(64) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    amount_mad      NUMERIC(12, 2) NOT NULL CHECK (amount_mad > 0),
    reason          VARCHAR(255) NOT NULL,
    processed_by    VARCHAR(128) NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_payment_refund_payment ON payment_refund (payment_id, created_at DESC);

CREATE TABLE payment_outbox_event (
    id           UUID PRIMARY KEY,
    event_id     UUID NOT NULL UNIQUE,
    event_type   VARCHAR(64) NOT NULL,
    aggregate_id VARCHAR(128) NOT NULL,
    payload_json TEXT NOT NULL,
    status       VARCHAR(24) NOT NULL CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    attempts     INT NOT NULL DEFAULT 0,
    last_error   VARCHAR(500),
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    sent_at      TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_payment_outbox_status ON payment_outbox_event (status, created_at);

