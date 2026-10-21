CREATE TABLE auth_sessions (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES accounts(id),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL,
    last_activity_at TIMESTAMPTZ NOT NULL,
    absolute_expires_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT ck_session_expiry CHECK (
        created_at <= last_activity_at AND last_activity_at < expires_at
        AND expires_at <= absolute_expires_at
    )
);
CREATE INDEX ix_auth_sessions_account ON auth_sessions(account_id);
CREATE INDEX ix_auth_sessions_expiry ON auth_sessions(absolute_expires_at);

CREATE TABLE refresh_token_history (
    token_hash VARCHAR(64) PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES auth_sessions(id),
    replaced_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_refresh_history_session ON refresh_token_history(session_id);

CREATE TABLE external_identities (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES accounts(id),
    provider VARCHAR(32) NOT NULL CHECK (provider = 'GOOGLE'),
    provider_subject VARCHAR(255) NOT NULL CHECK (length(btrim(provider_subject)) > 0),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_external_provider_subject UNIQUE (provider, provider_subject),
    CONSTRAINT uk_external_account_provider UNIQUE (account_id, provider)
);

CREATE TABLE pending_external_logins (
    id UUID PRIMARY KEY,
    provider_subject VARCHAR(255) NOT NULL CHECK (length(btrim(provider_subject)) > 0),
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ
);
CREATE INDEX ix_pending_external_expiry ON pending_external_logins(expires_at);
