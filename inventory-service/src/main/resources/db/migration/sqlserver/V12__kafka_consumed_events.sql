-- V12 Migration: Kafka idempotent consumer deduplication table (SQL Server)

IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[consumed_events]') AND type in (N'U'))
BEGIN
    CREATE TABLE [dbo].[consumed_events] (
        [event_id] NVARCHAR(128) PRIMARY KEY,
        [topic] NVARCHAR(128) NOT NULL,
        [consumer_group] NVARCHAR(128) NOT NULL,
        [payload_hash] NVARCHAR(64) NULL,
        [consumed_at] DATETIMEOFFSET NOT NULL DEFAULT CURRENT_TIMESTAMP
    );

    CREATE INDEX idx_consumed_events_at ON [dbo].[consumed_events](consumed_at);
END
GO

