-- V10 Migration: Add actor/source tracking to stock_transactions and 24h idempotency_keys table (SQL Server)

ALTER TABLE [dbo].[stock_transactions] ADD [created_by] NVARCHAR(100) NULL;
ALTER TABLE [dbo].[stock_transactions] ADD [source] NVARCHAR(64) NULL;
GO

CREATE INDEX idx_stk_tx_actor ON [dbo].[stock_transactions](created_by);
GO

IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[idempotency_keys]') AND type in (N'U'))
BEGIN
    CREATE TABLE [dbo].[idempotency_keys] (
        [idempotency_key] NVARCHAR(128) PRIMARY KEY,
        [endpoint] NVARCHAR(255) NOT NULL,
        [request_hash] NVARCHAR(64) NOT NULL,
        [response_status] INT NOT NULL,
        [response_body] VARCHAR(MAX) NOT NULL,
        [created_at] DATETIMEOFFSET NOT NULL DEFAULT CURRENT_TIMESTAMP,
        [expires_at] DATETIMEOFFSET NOT NULL
    );

    CREATE INDEX idx_idemp_exp ON [dbo].[idempotency_keys](expires_at);
END
GO




