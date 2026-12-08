-- V15 Migration: Append-only audit trail table
DECLARE
    v_count NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_count FROM user_tables WHERE table_name = 'AUDIT_EVENTS';
    IF v_count = 0 THEN
        EXECUTE IMMEDIATE '
            CREATE TABLE audit_events (
                id NUMBER(19,0) GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                actor VARCHAR2(100) NOT NULL,
                action VARCHAR2(100) NOT NULL,
                entity_type VARCHAR2(100) NOT NULL,
                entity_id VARCHAR2(100),
                details CLOB,
                created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
            )
        ';
        EXECUTE IMMEDIATE 'CREATE INDEX idx_ae_actor ON audit_events(actor)';
        EXECUTE IMMEDIATE 'CREATE INDEX idx_ae_created_at ON audit_events(created_at)';
        EXECUTE IMMEDIATE 'CREATE INDEX idx_ae_action ON audit_events(action)';
    END IF;
END;
/
