ALTER TABLE invoices
    ADD COLUMN number VARCHAR(40) UNIQUE,
    ADD COLUMN due_date DATE,
    ADD COLUMN issued_snapshot JSONB,
    ADD COLUMN payment_reference VARCHAR(25) UNIQUE,
    ADD CONSTRAINT ck_invoice_snapshot CHECK (issued_snapshot IS NULL OR
        (lifecycle = 'ISSUED' AND number IS NOT NULL AND due_date IS NOT NULL AND payment_reference IS NOT NULL));

ALTER TABLE payments ADD COLUMN cash_entry_id UUID REFERENCES cash_entries(id);
CREATE INDEX ix_payments_invoice_host ON payments(invoice_id, host_id) WHERE invoice_id IS NOT NULL;

ALTER TABLE supported_banks ADD COLUMN bin VARCHAR(6) CHECK (bin ~ '^[0-9]{6}$');
UPDATE supported_banks b SET bin=v.bin FROM (VALUES
    ('VCB','970436'), ('ICB','970415'), ('BIDV','970418'), ('VBA','970405'),
    ('MB','970422'), ('TCB','970407'), ('ACB','970416'), ('VPB','970432'),
    ('TPB','970423'), ('OCB','970448'), ('HDB','970437'), ('VIB','970441')
) AS v(code,bin) WHERE b.bank_code=v.code;
