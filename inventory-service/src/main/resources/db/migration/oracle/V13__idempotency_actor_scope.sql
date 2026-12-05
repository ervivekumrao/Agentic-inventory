-- V13 Migration: Scope idempotency_keys by actor and add IN_PROGRESS/COMPLETED status (Oracle)

ALTER TABLE idempotency_keys ADD (
    actor VARCHAR2(128) DEFAULT 'anonymous' NOT NULL,
    status VARCHAR2(16) DEFAULT 'COMPLETED' NOT NULL
);

ALTER TABLE idempotency_keys DROP PRIMARY KEY;

ALTER TABLE idempotency_keys ADD CONSTRAINT pk_idempotency_keys PRIMARY KEY (actor, idempotency_key);
