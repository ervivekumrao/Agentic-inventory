-- V12 Migration: Kafka idempotent consumer deduplication table (PostgreSQL)

CREATE TABLE IF NOT EXISTS consumed_events (
    event_id VARCHAR(128) PRIMARY KEY,
    topic VARCHAR(128) NOT NULL,
    consumer_group VARCHAR(128) NOT NULL,
    payload_hash VARCHAR(64),
    consumed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_consumed_events_at ON consumed_events(consumed_at);
