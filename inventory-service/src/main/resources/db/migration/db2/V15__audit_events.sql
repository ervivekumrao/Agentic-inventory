-- V15 Migration: Append-only audit trail table
CREATE TABLE audit_events (
    id BIGINT NOT NULL GENERATED ALWAYS AS IDENTITY (START WITH 1 INCREMENT BY 1),
    actor VARCHAR(100) NOT NULL,
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(100) NOT NULL,
    entity_id VARCHAR(100),
    details VARCHAR(4000),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

CREATE INDEX idx_ae_actor ON audit_events(actor);
CREATE INDEX idx_ae_created_at ON audit_events(created_at);
CREATE INDEX idx_ae_action ON audit_events(action);
