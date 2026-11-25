ALTER TABLE invoices ADD COLUMN draft_calculation JSONB,
    ADD COLUMN draft_created_by UUID REFERENCES accounts(id),
    ADD COLUMN draft_created_at TIMESTAMPTZ,
    ADD COLUMN draft_past_due_confirmed BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE rental_contracts ADD COLUMN payment_term_days INTEGER
    CHECK (payment_term_days >= 0);

CREATE TABLE invoice_draft_history (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    invoice_id UUID NOT NULL,
    period_id UUID NOT NULL REFERENCES billing_periods(id),
    actor_id UUID NOT NULL REFERENCES accounts(id),
    operation VARCHAR(20) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    previous_state JSONB,
    new_state JSONB
);
CREATE INDEX ix_invoice_draft_history_invoice ON invoice_draft_history(invoice_id,id);
