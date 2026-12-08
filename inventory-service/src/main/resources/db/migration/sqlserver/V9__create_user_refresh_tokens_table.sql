-- V9 Migration: Create user_refresh_tokens table for Session Refresh Token Architecture
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[user_refresh_tokens]') AND type in (N'U'))
BEGIN
    CREATE TABLE [dbo].[user_refresh_tokens] (
        [id] BIGINT IDENTITY(1,1) PRIMARY KEY,
        [username] NVARCHAR(255) NOT NULL,
        [token_hash] NVARCHAR(255) NOT NULL UNIQUE,
        [expires_at] DATETIMEOFFSET NOT NULL,
        [revoked] BIT NOT NULL DEFAULT 0,
        [created_at] DATETIMEOFFSET NOT NULL DEFAULT CURRENT_TIMESTAMP
    );

    CREATE INDEX idx_user_refresh_tokens_username ON [dbo].[user_refresh_tokens](username);
    CREATE INDEX idx_user_refresh_tokens_hash ON [dbo].[user_refresh_tokens](token_hash);
END
GO

