-- V9 Migration: Create user_refresh_tokens table for Session Refresh Token Architecture
CREATE TABLE user_refresh_tokens (
    id BIGINT NOT NULL GENERATED ALWAYS AS IDENTITY (START WITH 1 INCREMENT BY 1),
    username VARCHAR(255) NOT NULL,
    token_hash VARCHAR(255) NOT NULL UNIQUE,
    expires_at TIMESTAMP NOT NULL,
    revoked SMALLINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

CREATE INDEX idx_urt_username ON user_refresh_tokens(username);
CREATE INDEX idx_urt_hash ON user_refresh_tokens(token_hash);
