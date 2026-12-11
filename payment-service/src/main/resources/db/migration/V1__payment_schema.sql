CREATE TABLE payments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    idempotency_key VARCHAR(120) NOT NULL,
    request_hash CHAR(64) NOT NULL,
    source_wallet_id BIGINT NOT NULL,
    destination_wallet_id BIGINT NOT NULL,
    currency CHAR(3) NOT NULL,
    amount DECIMAL(19,4) NOT NULL,
    status VARCHAR(30) NOT NULL,
    failure_code VARCHAR(60) NULL,
    correlation_id VARCHAR(100) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,

    PRIMARY KEY (id),
    CONSTRAINT uk_payment_key UNIQUE (idempotency_key),
    CONSTRAINT ck_payment_amount CHECK (amount > 0),
    CONSTRAINT ck_payment_wallets CHECK (source_wallet_id <> destination_wallet_id),
    INDEX ix_payments_status_updated (status, updated_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE payment_saga_steps (
    id BIGINT NOT NULL AUTO_INCREMENT,
    payment_id BIGINT NOT NULL,
    step_name VARCHAR(30) NOT NULL,
    operation_id VARCHAR(120) NOT NULL,
    state VARCHAR(30) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6) NULL,
    lease_owner VARCHAR(100) NULL,
    lease_until DATETIME(6) NULL,
    updated_at DATETIME(6) NOT NULL,

    PRIMARY KEY (id),
    CONSTRAINT fk_saga_payment FOREIGN KEY (payment_id) REFERENCES payments (id),
    CONSTRAINT uk_payment_step UNIQUE (payment_id, step_name),
    CONSTRAINT uk_saga_operation UNIQUE (operation_id),
    INDEX ix_saga_due (state, next_attempt_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE payment_outbox (
    event_id CHAR(36) NOT NULL,
    aggregate_id BIGINT NOT NULL,
    topic VARCHAR(120) NOT NULL,
    event_key VARCHAR(120) NOT NULL,
    payload JSON NOT NULL,
    status VARCHAR(20) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6) NOT NULL,
    locked_until DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,

    PRIMARY KEY (event_id),
    INDEX ix_payment_outbox_due (status, next_attempt_at, event_id),
    INDEX ix_payment_outbox_status_created (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE payment_inbox (
    id BIGINT NOT NULL AUTO_INCREMENT,
    event_id CHAR(36) NOT NULL,
    operation_id VARCHAR(120) NOT NULL,
    payment_id BIGINT NOT NULL,
    result VARCHAR(20) NOT NULL,
    processed_at DATETIME(6) NOT NULL,

    PRIMARY KEY (id),
    CONSTRAINT uk_payment_inbox_event UNIQUE (event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;