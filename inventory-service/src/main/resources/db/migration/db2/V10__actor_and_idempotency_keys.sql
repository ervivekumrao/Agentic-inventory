-- V10 Migration: Add actor/source tracking to stock_transactions and 24h idempotency_keys table (IBM DB2)

ALTER TABLE stock_transactions ADD COLUMN created_by VARCHAR(100);
ALTER TABLE stock_transactions ADD COLUMN source VARCHAR(64);
CREATE INDEX idx_stk_tx_actor ON stock_transactions(created_by);

CREATE TABLE idempotency_keys (
    idempotency_key VARCHAR(128) NOT NULL PRIMARY KEY,
    endpoint VARCHAR(255) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    response_status INT NOT NULL,
    response_body CLOB NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_idemp_exp ON idempotency_keys(expires_at);
