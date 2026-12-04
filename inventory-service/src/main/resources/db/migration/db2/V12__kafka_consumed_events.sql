-- V12 Migration: Kafka idempotent consumer deduplication table (IBM DB2)

CREATE TABLE consumed_events (
    event_id VARCHAR(128) NOT NULL PRIMARY KEY,
    topic VARCHAR(128) NOT NULL,
    consumer_group VARCHAR(128) NOT NULL,
    payload_hash VARCHAR(64),
    consumed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_consumed_events_at ON consumed_events(consumed_at);
