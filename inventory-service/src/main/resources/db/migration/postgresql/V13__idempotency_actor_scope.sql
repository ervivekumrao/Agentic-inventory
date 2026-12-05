-- V13 Migration: Scope idempotency_keys by actor and add IN_PROGRESS/COMPLETED status (PostgreSQL & H2)

CREATE TABLE idempotency_keys_v13 (
    actor VARCHAR(128) NOT NULL DEFAULT 'anonymous',
    idempotency_key VARCHAR(128) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'COMPLETED',
    endpoint VARCHAR(255) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    response_status INT NOT NULL,
    response_body TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP NOT NULL,
    PRIMARY KEY (actor, idempotency_key)
);

INSERT INTO idempotency_keys_v13 (
    actor, idempotency_key, status, endpoint, request_hash, response_status, response_body, created_at, expires_at
)
SELECT
    'anonymous', idempotency_key, 'COMPLETED', endpoint, request_hash, response_status, response_body, created_at, expires_at
FROM idempotency_keys;

DROP TABLE idempotency_keys;
ALTER TABLE idempotency_keys_v13 RENAME TO idempotency_keys;

CREATE INDEX IF NOT EXISTS idx_idemp_exp ON idempotency_keys(expires_at);
