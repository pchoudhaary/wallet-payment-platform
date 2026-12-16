ALTER TABLE wallet_operations
    ADD COLUMN request_amount DECIMAL(19,4) NULL,
    ADD COLUMN request_currency VARCHAR(3) NULL;