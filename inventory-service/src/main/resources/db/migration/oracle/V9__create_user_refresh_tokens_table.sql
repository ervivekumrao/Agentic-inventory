-- V9 Migration: Create user_refresh_tokens table for Session Refresh Token Architecture
DECLARE
    v_count NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_count FROM user_tables WHERE table_name = 'USER_REFRESH_TOKENS';
    IF v_count = 0 THEN
        EXECUTE IMMEDIATE '
            CREATE TABLE user_refresh_tokens (
                id NUMBER(19,0) GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                username VARCHAR2(255) NOT NULL,
                token_hash VARCHAR2(255) NOT NULL UNIQUE,
                expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
                revoked NUMBER(1,0) DEFAULT 0 NOT NULL,
                created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
            )
        ';
        EXECUTE IMMEDIATE 'CREATE INDEX idx_urt_username ON user_refresh_tokens(username)';
        EXECUTE IMMEDIATE 'CREATE INDEX idx_urt_hash ON user_refresh_tokens(token_hash)';
    END IF;
END;
/
