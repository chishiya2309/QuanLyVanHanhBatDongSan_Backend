-- UC50: Invoice issuance enhancements (issued_by, past_due_reason, confirmed_payment_mode,
-- request idempotency table, and UC61 Transactional Outbox).
-- Reuses existing uc37_invoice_guard / uc37_period_guard immutability triggers,
-- invoice_draft_history audit table, and UNIQUE constraints on invoices(number, payment_reference).

ALTER TABLE invoices
    ADD COLUMN issued_by UUID REFERENCES accounts(id),
    ADD COLUMN past_due_reason VARCHAR(500),
    ADD COLUMN confirmed_payment_mode VARCHAR(30)
        CHECK (confirmed_payment_mode IN ('POLICY_DEFAULT', 'CASH_ONLY_OVERRIDE'));

CREATE TABLE invoice_issuance_requests (
    host_id UUID NOT NULL REFERENCES hosts(id),
    request_key VARCHAR(128) NOT NULL,
    invoice_id UUID NOT NULL REFERENCES invoices(id),
    request_hash VARCHAR(64) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PROCESSING', 'COMPLETED')),
    response_payload JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (host_id, request_key)
);

CREATE INDEX ix_invoice_issuance_requests_invoice
    ON invoice_issuance_requests(invoice_id, created_at DESC);

CREATE TABLE invoice_notification_outbox (
    id UUID PRIMARY KEY,
    event_key VARCHAR(128) NOT NULL UNIQUE,
    invoice_id UUID NOT NULL REFERENCES invoices(id),
    host_id UUID NOT NULL REFERENCES hosts(id),
    customer_id UUID NOT NULL REFERENCES customers(id),
    event_type VARCHAR(40) NOT NULL CHECK (event_type = 'NEW_INVOICE'),
    payload JSONB NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'PROCESSING', 'SUCCEEDED', 'PARTIAL_FAILED', 'FAILED', 'NO_CHANNEL')),
    channel_states JSONB NOT NULL DEFAULT '{}'::jsonb,
    attempt_count INTEGER NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    max_attempts INTEGER NOT NULL DEFAULT 5 CHECK (max_attempts > 0),
    next_retry_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    lease_until TIMESTAMPTZ,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_invoice_outbox_ready
    ON invoice_notification_outbox(status, next_retry_at, lease_until)
    WHERE status IN ('PENDING', 'PROCESSING', 'PARTIAL_FAILED');

CREATE INDEX ix_invoice_outbox_invoice
    ON invoice_notification_outbox(invoice_id);
