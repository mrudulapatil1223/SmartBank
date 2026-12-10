CREATE TABLE IF NOT EXISTS customers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL
);
CREATE TABLE IF NOT EXISTS accounts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    type VARCHAR(12) NOT NULL,
    balance DECIMAL(19,2) NOT NULL DEFAULT 0,
    FOREIGN KEY (customer_id) REFERENCES customers(id),
    CHECK (balance >= 0)
);
CREATE TABLE IF NOT EXISTS bank_transactions (
    reference CHAR(36) PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    request_key VARCHAR(64) NOT NULL,
    sender_id BIGINT,
    receiver_id BIGINT NOT NULL,
    amount DECIMAL(19,2) NOT NULL,
    status VARCHAR(12) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE (customer_id, request_key),
    FOREIGN KEY (customer_id) REFERENCES customers(id),
    FOREIGN KEY (sender_id) REFERENCES accounts(id),
    FOREIGN KEY (receiver_id) REFERENCES accounts(id),
    CHECK (amount > 0)
);
CREATE TABLE IF NOT EXISTS ledger_entries (
    reference CHAR(36) NOT NULL,
    account_id BIGINT NOT NULL,
    direction VARCHAR(6) NOT NULL,
    amount DECIMAL(19,2) NOT NULL,
    PRIMARY KEY (reference, account_id),
    FOREIGN KEY (reference) REFERENCES bank_transactions(reference),
    FOREIGN KEY (account_id) REFERENCES accounts(id)
);
