CREATE TABLE invoice_payment_links (
    id UUID PRIMARY KEY,
    invoice_id UUID NOT NULL REFERENCES invoices(id),
    host_id UUID NOT NULL REFERENCES hosts(id),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_invoice_payment_links_invoice ON invoice_payment_links(invoice_id, revoked, expires_at DESC);

CREATE TABLE payment_proofs (
    id UUID PRIMARY KEY,
    invoice_id UUID NOT NULL REFERENCES invoices(id),
    host_id UUID NOT NULL REFERENCES hosts(id),
    customer_id UUID REFERENCES customers(id),
    submitted_amount BIGINT NOT NULL CHECK (submitted_amount > 0),
    storage_key VARCHAR(500) NOT NULL,
    file_hash VARCHAR(64) NOT NULL,
    bank_transaction_ref VARCHAR(100),
    ocr_status VARCHAR(30) NOT NULL CHECK (ocr_status IN ('SUCCESS', 'UNREADABLE', 'OCR_UNAVAILABLE')),
    ocr_extracted_amount BIGINT,
    ocr_extracted_account VARCHAR(50),
    ocr_extracted_content VARCHAR(500),
    ocr_raw_text TEXT,
    match_status VARCHAR(30) NOT NULL CHECK (match_status IN ('EXACT_MATCH', 'NEEDS_REVIEW', 'NEEDS_MANUAL_CHECK')),
    mismatch_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    mismatch_detail TEXT,
    status VARCHAR(30) NOT NULL CHECK (status IN ('PENDING_HOST_APPROVAL', 'APPROVED', 'REJECTED', 'REPLACED')),
    replaced_by_id UUID REFERENCES payment_proofs(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_payment_proofs_invoice_status ON payment_proofs(invoice_id, status, created_at DESC);
CREATE INDEX ix_payment_proofs_host_status ON payment_proofs(host_id, status, created_at DESC);

CREATE UNIQUE INDEX uk_payment_proofs_file_hash
    ON payment_proofs(file_hash)
    WHERE status <> 'REPLACED';

CREATE UNIQUE INDEX uk_payment_proofs_bank_ref
    ON payment_proofs(bank_transaction_ref)
    WHERE status <> 'REPLACED' AND bank_transaction_ref IS NOT NULL;
