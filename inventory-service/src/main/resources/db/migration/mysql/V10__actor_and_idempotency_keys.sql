-- V10 Migration: Add actor/source tracking to stock_transactions and 24h idempotency_keys table (MySQL / MariaDB)

ALTER TABLE stock_transactions ADD COLUMN created_by VARCHAR(100);
ALTER TABLE stock_transactions ADD COLUMN source VARCHAR(64);
CREATE INDEX idx_stk_tx_actor ON stock_transactions(created_by);

CREATE TABLE IF NOT EXISTS idempotency_keys (
    idempotency_key VARCHAR(128) PRIMARY KEY,
    endpoint VARCHAR(255) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    response_status INT NOT NULL,
    response_body TEXT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at DATETIME NOT NULL,
    INDEX idx_idemp_exp (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
