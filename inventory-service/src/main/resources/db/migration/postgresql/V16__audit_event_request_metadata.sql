-- V16 Migration: Add request metadata columns to audit_events
ALTER TABLE audit_events ADD COLUMN IF NOT EXISTS request_id VARCHAR(100);
ALTER TABLE audit_events ADD COLUMN IF NOT EXISTS client_ip VARCHAR(64);
ALTER TABLE audit_events ADD COLUMN IF NOT EXISTS user_agent VARCHAR(512);
