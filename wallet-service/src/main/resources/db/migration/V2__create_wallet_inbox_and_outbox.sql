CREATE TABLE wallet_inbox (
    id BIGINT NOT NULL AUTO_INCREMENT,
    event_id CHAR(36) NOT NULL,
    operation_id VARCHAR(120) NOT NULL,
    processed_at DATETIME(6) NOT NULL,

    PRIMARY KEY (id),
    CONSTRAINT uk_wallet_inbox_event UNIQUE (event_id)
) ENGINE = InnoDB;

CREATE TABLE wallet_outbox (
    id BIGINT NOT NULL AUTO_INCREMENT,
    event_id CHAR(36) NOT NULL,
    topic VARCHAR(120) NOT NULL,
    event_key VARCHAR(120) NOT NULL,
    payload JSON NOT NULL,
    status VARCHAR(20) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL,

    PRIMARY KEY (id),
    CONSTRAINT uk_wallet_outbox_event UNIQUE (event_id),
    CONSTRAINT ck_wallet_outbox_status CHECK (status IN ('PENDING', 'SENT')),
    INDEX ix_wallet_outbox_due (status, next_attempt_at, id)
) ENGINE = InnoDB;