-- V13 Migration: Scope idempotency_keys by actor and add IN_PROGRESS/COMPLETED status (MySQL / MariaDB)

ALTER TABLE idempotency_keys
    ADD COLUMN actor VARCHAR(128) NOT NULL DEFAULT 'anonymous',
    ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'COMPLETED',
    DROP PRIMARY KEY,
    ADD PRIMARY KEY (actor, idempotency_key);
