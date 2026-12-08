-- V11 Migration: Add soft-delete deleted_at column and index to inventory_items (SQL Server)

IF COL_LENGTH('dbo.inventory_items', 'deleted_at') IS NULL
BEGIN
    ALTER TABLE [dbo].[inventory_items] ADD [deleted_at] DATETIMEOFFSET NULL;
END
GO

IF NOT EXISTS (SELECT * FROM sys.indexes WHERE name = 'idx_inv_deleted_at' AND object_id = OBJECT_ID(N'[dbo].[inventory_items]'))
BEGIN
    CREATE INDEX idx_inv_deleted_at ON [dbo].[inventory_items](deleted_at);
END
GO


