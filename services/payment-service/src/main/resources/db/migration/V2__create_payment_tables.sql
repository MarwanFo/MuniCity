CREATE SEQUENCE receipt_seq START WITH 100 INCREMENT BY 1;

CREATE TABLE payment_transaction (
    id              UUID PRIMARY KEY,
    payment_id      VARCHAR(64) NOT NULL UNIQUE,
    reference_id    VARCHAR(128) NOT NULL,
    citizen_id      VARCHAR(128) NOT NULL,
    amount_mad      NUMERIC(12, 2) NOT NULL CHECK (amount_mad > 0),
    currency        VARCHAR(8) NOT NULL DEFAULT 'MAD',
    method          VARCHAR(32) NOT NULL CHECK (method IN ('CASH', 'CARD_SIMULATED', 'MOBILE_SIMULATED')),
    status          VARCHAR(40) NOT NULL CHECK (status IN ('PENDING', 'EN_ATTENTE_REGISTRE_NATIONAL', 'PAID', 'FAILED', 'REFUNDED')),
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    request_hash    VARCHAR(64) NOT NULL,
    receipt_number  VARCHAR(64) UNIQUE,
    paid_at         TIMESTAMP WITH TIME ZONE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_payment_citizen ON payment_transaction (citizen_id, created_at DESC);
CREATE INDEX idx_payment_reference ON payment_transaction (reference_id, status);

