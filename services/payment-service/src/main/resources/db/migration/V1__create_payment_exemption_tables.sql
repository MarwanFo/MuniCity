CREATE TABLE household_exemption_quota (
    household_id       VARCHAR(128) NOT NULL,
    fiscal_year        INT NOT NULL CHECK (fiscal_year >= 2000 AND fiscal_year <= 2100),
    annual_cap_mad     NUMERIC(12, 2) NOT NULL CHECK (annual_cap_mad >= 0),
    used_exemption_mad NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (used_exemption_mad >= 0),
    version            BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (household_id, fiscal_year)
);

CREATE TABLE fee_assessment (
    id                    UUID PRIMARY KEY,
    reference_id          VARCHAR(128) NOT NULL UNIQUE,
    citizen_id            VARCHAR(128) NOT NULL,
    household_id          VARCHAR(128) NOT NULL,
    fiscal_year           INT NOT NULL CHECK (fiscal_year >= 2000 AND fiscal_year <= 2100),
    base_amount_mad       NUMERIC(12, 2) NOT NULL CHECK (base_amount_mad > 0),
    exemption_applied_mad NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    net_amount_mad        NUMERIC(12, 2) NOT NULL CHECK (net_amount_mad >= 0),
    registry_category     VARCHAR(64),
    status                VARCHAR(40) NOT NULL CHECK (status IN ('CALCULATED', 'EN_ATTENTE_REGISTRE_NATIONAL', 'PAID')),
    recalc_attempts       INT NOT NULL DEFAULT 0,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_fee_assessment_status ON fee_assessment (status, updated_at);
CREATE INDEX idx_fee_assessment_citizen ON fee_assessment (citizen_id, fiscal_year);

