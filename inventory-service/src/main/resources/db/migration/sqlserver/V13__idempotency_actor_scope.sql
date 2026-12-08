-- V13 Migration: Scope idempotency_keys by actor and add IN_PROGRESS/COMPLETED status (SQL Server)

IF COL_LENGTH('dbo.idempotency_keys', 'actor') IS NULL
BEGIN
    ALTER TABLE [dbo].[idempotency_keys] ADD [actor] NVARCHAR(128) NOT NULL CONSTRAINT df_idemp_actor DEFAULT 'anonymous';
END
GO

IF COL_LENGTH('dbo.idempotency_keys', 'status') IS NULL
BEGIN
    ALTER TABLE [dbo].[idempotency_keys] ADD [status] NVARCHAR(16) NOT NULL CONSTRAINT df_idemp_status DEFAULT 'COMPLETED';
END
GO

DECLARE @pkName NVARCHAR(256);
SELECT @pkName = kc.name
FROM sys.key_constraints kc
WHERE kc.parent_object_id = OBJECT_ID(N'[dbo].[idempotency_keys]')
  AND kc.[type] = N'PK';

IF @pkName IS NOT NULL AND @pkName <> N'pk_idempotency_keys'
BEGIN
    DECLARE @dropSql NVARCHAR(MAX) = N'ALTER TABLE [dbo].[idempotency_keys] DROP CONSTRAINT ' + QUOTENAME(@pkName) + N';';
    EXEC sp_executesql @dropSql;
END
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.key_constraints
    WHERE name = N'pk_idempotency_keys'
      AND parent_object_id = OBJECT_ID(N'[dbo].[idempotency_keys]')
)
BEGIN
    EXEC sp_executesql N'ALTER TABLE [dbo].[idempotency_keys] ADD CONSTRAINT pk_idempotency_keys PRIMARY KEY ([actor], [idempotency_key]);';
END
GO

