ALTER TABLE payment_proofs
    ADD COLUMN approved_by UUID REFERENCES accounts(id),
    ADD COLUMN approved_at TIMESTAMPTZ,
    ADD COLUMN approved_amount BIGINT CHECK (approved_amount IS NULL OR approved_amount > 0),
    ADD COLUMN payment_id UUID UNIQUE REFERENCES payments(id),
    ADD COLUMN overpayment_amount BIGINT NOT NULL DEFAULT 0 CHECK (overpayment_amount >= 0),
    ADD COLUMN overpayment_handling VARCHAR(30) CHECK (
        overpayment_handling IS NULL
        OR overpayment_handling IN ('REFUND_OUTSIDE', 'CARRY_FORWARD_NEXT_PERIOD')
    ),
    ADD COLUMN overpayment_note VARCHAR(500),
    ADD COLUMN rejected_by UUID REFERENCES accounts(id),
    ADD COLUMN rejected_at TIMESTAMPTZ,
    ADD COLUMN rejection_reason VARCHAR(500);

CREATE INDEX ix_payment_proofs_host_pending_created
    ON payment_proofs(host_id, created_at DESC)
    WHERE status = 'PENDING_HOST_APPROVAL';
