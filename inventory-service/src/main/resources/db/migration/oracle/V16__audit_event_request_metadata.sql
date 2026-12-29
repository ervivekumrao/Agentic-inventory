-- V16 Migration: Add request metadata columns to audit_events
ALTER TABLE audit_events ADD (
    request_id VARCHAR2(100),
    client_ip VARCHAR2(64),
    user_agent VARCHAR2(512)
);
