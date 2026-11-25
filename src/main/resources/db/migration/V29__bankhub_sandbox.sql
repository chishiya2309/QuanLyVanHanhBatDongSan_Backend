CREATE TABLE bankhub_companies (
    host_id uuid NOT NULL REFERENCES hosts(id),
    mode varchar(10) NOT NULL,
    company_xid uuid NOT NULL,
    PRIMARY KEY (host_id, mode),
    UNIQUE (mode, company_xid)
);
ALTER TABLE automatic_payment_sessions
    ADD COLUMN bankhub_company_xid uuid,
    ADD COLUMN bankhub_token_xid uuid UNIQUE,
    ADD COLUMN bankhub_purpose varchar(40),
    ADD COLUMN bankhub_account_type varchar(30),
    ADD COLUMN bankhub_account_xid uuid,
    ADD COLUMN bankhub_auth_session_id uuid,
    ADD COLUMN bankhub_actor_id uuid;
ALTER TABLE automatic_payment_connections
    ADD COLUMN bankhub_outcome varchar(32);
CREATE TABLE bankhub_sandbox_webhooks (
    xid uuid PRIMARY KEY,
    event_type varchar(50) NOT NULL,
    token_xid uuid NOT NULL,
    account_xid uuid,
    account_type varchar(30),
    occurred_at timestamptz NOT NULL,
    received_at timestamptz NOT NULL DEFAULT now(),
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    attempts integer NOT NULL DEFAULT 0,
    outcome varchar(50)
);
CREATE INDEX ix_bankhub_webhook_pending ON bankhub_sandbox_webhooks(next_attempt_at) WHERE outcome IS NULL;
CREATE TABLE bankhub_sandbox_history_review (
    source_id uuid PRIMARY KEY REFERENCES funding_sources(id)
);
CREATE TABLE bankhub_sandbox_ipn (
    account_xid uuid NOT NULL,
    transaction_id varchar(100) NOT NULL,
    source_id uuid NOT NULL REFERENCES funding_sources(id),
    occurred_at timestamptz,
    received_at timestamptz NOT NULL DEFAULT now(),
    direction varchar(6) NOT NULL CHECK (direction IN ('credit', 'debit')),
    amount numeric NOT NULL CHECK (amount >= 0),
    payment_code varchar(255),
    decision varchar(40) NOT NULL,
    PRIMARY KEY (account_xid, transaction_id)
);
