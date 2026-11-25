-- UC52: Security audit logs (E1a2), payment cancel reasons (VOIDED), and query/filter indexes.

ALTER TABLE payments
    ADD COLUMN cancel_reason VARCHAR(500);

CREATE TABLE security_audit_logs (
    id UUID PRIMARY KEY,
    actor_account_id UUID REFERENCES accounts(id),
    actor_role VARCHAR(30) NOT NULL,
    host_id UUID,
    customer_id UUID,
    resource_type VARCHAR(50) NOT NULL,
    resource_id UUID,
    event_type VARCHAR(60) NOT NULL,
    detail VARCHAR(500) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_security_audit_occurred
    ON security_audit_logs(occurred_at DESC);

CREATE INDEX ix_security_audit_resource
    ON security_audit_logs(resource_type, resource_id, occurred_at DESC);

CREATE INDEX ix_invoices_issued_due
    ON invoices(due_date)
    WHERE lifecycle = 'ISSUED';

CREATE INDEX ix_billing_periods_from_date_id
    ON billing_periods(from_date DESC, id);

CREATE INDEX ix_bank_transfers_needs_review
    ON bank_transfers(host_id, occurred_at DESC)
    WHERE status = 'NEEDS_REVIEW';
