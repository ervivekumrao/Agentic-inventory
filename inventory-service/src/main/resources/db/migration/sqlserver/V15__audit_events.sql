-- V15 Migration: Append-only audit trail table
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[audit_events]') AND type in (N'U'))
BEGIN
    CREATE TABLE [dbo].[audit_events] (
        [id] BIGINT IDENTITY(1,1) PRIMARY KEY,
        [actor] NVARCHAR(100) NOT NULL,
        [action] NVARCHAR(100) NOT NULL,
        [entity_type] NVARCHAR(100) NOT NULL,
        [entity_id] NVARCHAR(100),
        [details] NVARCHAR(MAX),
        [created_at] DATETIMEOFFSET NOT NULL DEFAULT CURRENT_TIMESTAMP
    );

    CREATE INDEX idx_audit_events_actor ON [dbo].[audit_events](actor);
    CREATE INDEX idx_audit_events_created_at ON [dbo].[audit_events](created_at);
    CREATE INDEX idx_audit_events_action ON [dbo].[audit_events](action);
END
GO

