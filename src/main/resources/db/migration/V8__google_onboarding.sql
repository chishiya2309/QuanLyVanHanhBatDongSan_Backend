ALTER TABLE accounts ADD COLUMN email_verified_at TIMESTAMPTZ;

-- Old, short-lived challenges have no verified email snapshot and cannot be upgraded safely.
DELETE FROM pending_external_logins;
ALTER TABLE pending_external_logins ADD COLUMN email VARCHAR(254) NOT NULL;
ALTER TABLE pending_external_logins ADD COLUMN suggested_name VARCHAR(255);
ALTER TABLE pending_external_logins ADD COLUMN purpose VARCHAR(32) NOT NULL;
ALTER TABLE pending_external_logins ADD COLUMN target_account_id UUID REFERENCES accounts(id);
ALTER TABLE pending_external_logins ADD CONSTRAINT ck_pending_google_purpose CHECK (
    (purpose = 'REGISTER_HOST' AND target_account_id IS NULL)
    OR (purpose = 'SET_PASSWORD' AND target_account_id IS NOT NULL)
);

-- Spring Session JDBC's PostgreSQL schema. These sessions contain OAuth state only.
CREATE TABLE spring_session (
    primary_id CHAR(36) NOT NULL PRIMARY KEY,
    session_id CHAR(36) NOT NULL,
    creation_time BIGINT NOT NULL,
    last_access_time BIGINT NOT NULL,
    max_inactive_interval INT NOT NULL,
    expiry_time BIGINT NOT NULL,
    principal_name VARCHAR(100)
);
CREATE UNIQUE INDEX spring_session_ix1 ON spring_session(session_id);
CREATE INDEX spring_session_ix2 ON spring_session(expiry_time);
CREATE INDEX spring_session_ix3 ON spring_session(principal_name);
CREATE TABLE spring_session_attributes (
    session_primary_id CHAR(36) NOT NULL REFERENCES spring_session(primary_id) ON DELETE CASCADE,
    attribute_name VARCHAR(200) NOT NULL,
    attribute_bytes BYTEA NOT NULL,
    PRIMARY KEY (session_primary_id, attribute_name)
);
