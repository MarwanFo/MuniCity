CREATE TABLE tax_asset (
    id            UUID PRIMARY KEY,
    reference     VARCHAR(64) NOT NULL UNIQUE,
    citizen_id    VARCHAR(128) NOT NULL,
    household_id  VARCHAR(128) NOT NULL,
    asset_type    VARCHAR(32) NOT NULL CHECK (asset_type IN ('PROPERTY', 'COMMERCIAL_ACTIVITY', 'SIGNAGE')),
    label         VARCHAR(200) NOT NULL,
    tax_base_mad  NUMERIC(12, 2) NOT NULL CHECK (tax_base_mad > 0),
    rate_percent  NUMERIC(5, 2) NOT NULL CHECK (rate_percent > 0 AND rate_percent <= 100),
    active        BOOLEAN NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_tax_asset_citizen ON tax_asset (citizen_id);
CREATE INDEX idx_tax_asset_household ON tax_asset (household_id);

CREATE TABLE tax_notice (
    id                   UUID PRIMARY KEY,
    reference            VARCHAR(64) NOT NULL UNIQUE,
    asset_id             UUID NOT NULL REFERENCES tax_asset(id),
    citizen_id           VARCHAR(128) NOT NULL,
    household_id         VARCHAR(128) NOT NULL,
    fiscal_year          INT NOT NULL CHECK (fiscal_year >= 2000 AND fiscal_year <= 2100),
    principal_amount_mad NUMERIC(12, 2) NOT NULL CHECK (principal_amount_mad > 0),
    penalty_amount_mad   NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    total_amount_mad     NUMERIC(12, 2) NOT NULL CHECK (total_amount_mad > 0),
    due_date             DATE NOT NULL,
    status               VARCHAR(32) NOT NULL CHECK (status IN ('TO_PAY', 'OVERDUE', 'PAID', 'CANCELLED')),
    issued_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    paid_at              TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_tax_notice_asset_year UNIQUE (asset_id, fiscal_year)
);

CREATE INDEX idx_tax_notice_citizen ON tax_notice (citizen_id, fiscal_year DESC);
CREATE INDEX idx_tax_notice_household ON tax_notice (household_id, fiscal_year DESC);

