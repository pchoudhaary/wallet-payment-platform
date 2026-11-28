


CREATE TABLE wallets (
    id BIGINT NOT NULL AUTO_INCREMENT,
    customer_id VARCHAR(100) NOT NULL,
    currency CHAR(3) NOT NULL,
    balance DECIMAL(19,4) NOT NULL DEFAULT 0.0000,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_wallet_owner_currency UNIQUE (customer_id, currency),
    CONSTRAINT ck_wallet_nonnegative CHECK (balance >= 0),
    CONSTRAINT ck_wallet_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COLLATE = utf8mb4_0900_as_cs;

CREATE TABLE wallet_operations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    operation_id VARCHAR(129) NOT NULL,
    wallet_id BIGINT NOT NULL,
    operation_type VARCHAR(20) NOT NULL,
    request_hash CHAR(64) NOT NULL,
    result_status VARCHAR(20) NOT NULL,
    response_json JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_wallet_operation UNIQUE (operation_id),
    CONSTRAINT ck_wallet_operation_type
        CHECK (operation_type IN ('CREATE', 'DEBIT', 'CREDIT')),
    CONSTRAINT ck_wallet_operation_result
        CHECK (result_status IN ('SUCCEEDED', 'REJECTED'))
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COLLATE = utf8mb4_0900_as_cs;

CREATE TABLE wallet_ledger (
    id BIGINT NOT NULL AUTO_INCREMENT,
    wallet_id BIGINT NOT NULL,
    operation_id VARCHAR(120) NOT NULL,
    entry_type VARCHAR(20) NOT NULL,
    amount DECIMAL(19,4) NOT NULL,
    balance_after DECIMAL(19,4) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_ledger_operation UNIQUE (operation_id),
    CONSTRAINT fk_ledger_wallet
        FOREIGN KEY (wallet_id) REFERENCES wallets (id),
    CONSTRAINT ck_ledger_entry_type CHECK (entry_type IN ('DEBIT', 'CREDIT')),
    CONSTRAINT ck_ledger_positive_amount CHECK (amount > 0),
    CONSTRAINT ck_ledger_nonnegative_balance CHECK (balance_after >= 0),
    INDEX ix_ledger_wallet_time (wallet_id, created_at, id)
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COLLATE = utf8mb4_0900_as_cs;

CREATE TRIGGER trg_wallet_ledger_reject_update
BEFORE UPDATE ON wallet_ledger
FOR EACH ROW
SIGNAL SQLSTATE '45000'
    SET MESSAGE_TEXT = 'Wallet ledger entries are immutable';

CREATE TRIGGER trg_wallet_ledger_reject_delete
BEFORE DELETE ON wallet_ledger
FOR EACH ROW
SIGNAL SQLSTATE '45000'
    SET MESSAGE_TEXT = 'Wallet ledger entries are immutable';