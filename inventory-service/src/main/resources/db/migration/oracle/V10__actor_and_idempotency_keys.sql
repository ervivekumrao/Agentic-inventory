-- V10 Migration: Add actor/source tracking to stock_transactions and 24h idempotency_keys table (Oracle)

ALTER TABLE stock_transactions ADD (
    created_by VARCHAR2(100),
    source VARCHAR2(64)
);

CREATE INDEX idx_stk_tx_actor ON stock_transactions(created_by);

CREATE TABLE idempotency_keys (
    idempotency_key VARCHAR2(128) PRIMARY KEY,
    endpoint VARCHAR2(255) NOT NULL,
    request_hash VARCHAR2(64) NOT NULL,
    response_status NUMBER(10,0) NOT NULL,
    response_body CLOB NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    expires_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_idemp_exp ON idempotency_keys(expires_at);
