-- V16 Migration: Add request metadata columns to audit_events
IF COL_LENGTH(N'dbo.audit_events', N'request_id') IS NULL
BEGIN
    ALTER TABLE [dbo].[audit_events] ADD [request_id] NVARCHAR(100) NULL;
END
GO
IF COL_LENGTH(N'dbo.audit_events', N'client_ip') IS NULL
BEGIN
    ALTER TABLE [dbo].[audit_events] ADD [client_ip] NVARCHAR(64) NULL;
END
GO
IF COL_LENGTH(N'dbo.audit_events', N'user_agent') IS NULL
BEGIN
    ALTER TABLE [dbo].[audit_events] ADD [user_agent] NVARCHAR(512) NULL;
END
GO
