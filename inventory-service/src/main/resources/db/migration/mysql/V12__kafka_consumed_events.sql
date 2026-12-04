-- V12 Migration: Kafka idempotent consumer deduplication table (MySQL / MariaDB)

CREATE TABLE IF NOT EXISTS consumed_events (
    event_id VARCHAR(128) PRIMARY KEY,
    topic VARCHAR(128) NOT NULL,
    consumer_group VARCHAR(128) NOT NULL,
    payload_hash VARCHAR(64),
    consumed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_consumed_events_at (consumed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
