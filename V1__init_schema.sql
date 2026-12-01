CREATE TABLE accounts (
    id           UUID          PRIMARY KEY,
    holder_name  VARCHAR(100)  NOT NULL,
    email        VARCHAR(150)  NOT NULL UNIQUE,
    balance      NUMERIC(19,2) NOT NULL DEFAULT 0,
    currency     VARCHAR(3)    NOT NULL,
    created_at   TIMESTAMPTZ   NOT NULL,
    CONSTRAINT chk_balance_non_negative CHECK (balance >= 0)
);

CREATE TABLE payments (
    id                      UUID          PRIMARY KEY,
    idempotency_key         VARCHAR(100)  NOT NULL UNIQUE,
    source_account_id       UUID          NOT NULL REFERENCES accounts (id),
    destination_account_id  UUID          NOT NULL REFERENCES accounts (id),
    amount                  NUMERIC(19,2) NOT NULL,
    currency                VARCHAR(3)    NOT NULL,
    status                  VARCHAR(20)   NOT NULL,
    description             VARCHAR(255),
    failure_reason          VARCHAR(255),
    created_at              TIMESTAMPTZ   NOT NULL,
    updated_at              TIMESTAMPTZ   NOT NULL,
    CONSTRAINT chk_amount_positive     CHECK (amount > 0),
    CONSTRAINT chk_different_accounts  CHECK (source_account_id <> destination_account_id)
);

CREATE INDEX idx_payments_source      ON payments (source_account_id);
CREATE INDEX idx_payments_destination ON payments (destination_account_id);
CREATE INDEX idx_payments_status      ON payments (status);
CREATE INDEX idx_payments_created_at  ON payments (created_at DESC);
