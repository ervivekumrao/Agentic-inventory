-- V16 Migration: Add request metadata columns to audit_events
ALTER TABLE audit_events ADD COLUMN request_id VARCHAR(100);
ALTER TABLE audit_events ADD COLUMN client_ip VARCHAR(64);
ALTER TABLE audit_events ADD COLUMN user_agent VARCHAR(512);
