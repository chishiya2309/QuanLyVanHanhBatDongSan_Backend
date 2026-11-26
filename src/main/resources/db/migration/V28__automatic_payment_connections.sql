CREATE TABLE automatic_payment_sessions (
    id uuid PRIMARY KEY,
    source_id uuid NOT NULL REFERENCES funding_sources(id),
    host_id uuid NOT NULL REFERENCES hosts(id),
    source_version bigint NOT NULL,
    provider varchar(40) NOT NULL,
    mode varchar(10) NOT NULL,
    code_hash varchar(64) NOT NULL,
    expires_at timestamptz NOT NULL,
    state varchar(24) NOT NULL
);
CREATE UNIQUE INDEX uk_automatic_payment_open_session
    ON automatic_payment_sessions(source_id) WHERE state IN ('STARTING', 'OPEN', 'VERIFYING', 'CANCEL_REQUESTED', 'CLEANUP_PENDING');

CREATE TABLE automatic_payment_connections (
    id uuid PRIMARY KEY,
    source_id uuid NOT NULL REFERENCES funding_sources(id),
    setup_session_id uuid NOT NULL UNIQUE REFERENCES automatic_payment_sessions(id),
    provider varchar(40) NOT NULL,
    mode varchar(10) NOT NULL,
    external_id varchar(100) NOT NULL,
    connected_at timestamptz NOT NULL,
    checked_at timestamptz,
    ended_at timestamptz,
    state varchar(24) NOT NULL,
    enabled boolean NOT NULL,
    version bigint NOT NULL
);
CREATE UNIQUE INDEX uk_automatic_payment_current_connection
    ON automatic_payment_connections(source_id) WHERE ended_at IS NULL;
CREATE UNIQUE INDEX uk_automatic_payment_external_connection
    ON automatic_payment_connections(provider, mode, external_id) WHERE ended_at IS NULL;

CREATE TABLE automatic_payment_windows (
    id uuid PRIMARY KEY,
    connection_id uuid NOT NULL REFERENCES automatic_payment_connections(id),
    started_at timestamptz NOT NULL,
    ended_at timestamptz,
    CONSTRAINT ck_automatic_payment_window CHECK (ended_at IS NULL OR ended_at >= started_at)
);
CREATE UNIQUE INDEX uk_automatic_payment_open_window
    ON automatic_payment_windows(connection_id) WHERE ended_at IS NULL;

CREATE TABLE automatic_payment_events (
    id uuid PRIMARY KEY,
    connection_id uuid NOT NULL REFERENCES automatic_payment_connections(id),
    source_id uuid NOT NULL REFERENCES funding_sources(id),
    provider varchar(40) NOT NULL,
    mode varchar(10) NOT NULL,
    event_id varchar(100) NOT NULL,
    occurred_at timestamptz,
    decision varchar(30) NOT NULL,
    CONSTRAINT uk_automatic_payment_event UNIQUE (source_id, provider, mode, event_id)
);
