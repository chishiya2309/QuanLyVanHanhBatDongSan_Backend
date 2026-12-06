-- UC51: Multi-session Invoice Dispatch Queue & Document Audit Log
-- Supports per-send history (sender, selected channels, custom message, delivery states),
-- 30-second rate limiting, paid-invoice resend flag (3b), and independent async retries (E9a).

CREATE TABLE invoice_dispatch_logs (
    id UUID PRIMARY KEY,
    invoice_id UUID NOT NULL REFERENCES invoices(id),
    host_id UUID NOT NULL REFERENCES hosts(id),
    customer_id UUID NOT NULL REFERENCES customers(id),
    sent_by UUID NOT NULL REFERENCES accounts(id),
    selected_channels JSONB NOT NULL,
    custom_message VARCHAR(500),
    paid_resend BOOLEAN NOT NULL DEFAULT FALSE,
    payload JSONB NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'PROCESSING', 'SUCCEEDED', 'PARTIAL_FAILED', 'FAILED')),
    channel_states JSONB NOT NULL DEFAULT '{}'::jsonb,
    notification_id UUID REFERENCES notifications(id),
    attempt_count INTEGER NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    max_attempts INTEGER NOT NULL DEFAULT 4 CHECK (max_attempts > 0),
    next_retry_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    lease_until TIMESTAMPTZ,
    last_error VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_invoice_dispatch_logs_invoice_created
    ON invoice_dispatch_logs(invoice_id, created_at DESC);

CREATE INDEX ix_invoice_dispatch_logs_ready
    ON invoice_dispatch_logs(status, next_retry_at, lease_until)
    WHERE status IN ('PENDING', 'PROCESSING', 'PARTIAL_FAILED');

CREATE INDEX ix_invoice_dispatch_logs_host
    ON invoice_dispatch_logs(host_id, created_at DESC);
