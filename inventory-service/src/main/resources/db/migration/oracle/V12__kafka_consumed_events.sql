-- V12 Migration: Kafka idempotent consumer deduplication table (Oracle)

CREATE TABLE consumed_events (
    event_id VARCHAR2(128) PRIMARY KEY,
    topic VARCHAR2(128) NOT NULL,
    consumer_group VARCHAR2(128) NOT NULL,
    payload_hash VARCHAR2(64),
    consumed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE INDEX idx_consumed_events_at ON consumed_events(consumed_at);
