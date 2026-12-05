-- V13 Migration: Scope idempotency_keys by actor and add IN_PROGRESS/COMPLETED status (IBM DB2)

ALTER TABLE idempotency_keys
    ADD COLUMN actor VARCHAR(128) NOT NULL DEFAULT 'anonymous'
    ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'COMPLETED';

CALL SYSPROC.ADMIN_CMD('REORG TABLE idempotency_keys');

ALTER TABLE idempotency_keys DROP PRIMARY KEY;

ALTER TABLE idempotency_keys ADD CONSTRAINT pk_idempotency_keys PRIMARY KEY (actor, idempotency_key);
