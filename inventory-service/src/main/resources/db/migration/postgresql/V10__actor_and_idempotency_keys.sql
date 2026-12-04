-- V10 Migration: Add actor/source tracking to stock_transactions and 24h idempotency_keys table (PostgreSQL)

ALTER TABLE stock_transactions ADD COLUMN IF NOT EXISTS created_by VARCHAR(100);
ALTER TABLE stock_transactions ADD COLUMN IF NOT EXISTS source VARCHAR(64);
CREATE INDEX IF NOT EXISTS idx_stk_tx_actor ON stock_transactions(created_by);

CREATE TABLE IF NOT EXISTS idempotency_keys (
    idempotency_key VARCHAR(128) PRIMARY KEY,
    endpoint VARCHAR(255) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    response_status INT NOT NULL,
    response_body TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_idemp_exp ON idempotency_keys(expires_at);
