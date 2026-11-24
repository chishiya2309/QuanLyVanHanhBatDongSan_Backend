ALTER TABLE cash_entries
    ADD COLUMN confirmed_at timestamptz,
    ADD COLUMN confirmed_by uuid REFERENCES accounts(id),
    ADD COLUMN method varchar(30),
    ADD COLUMN deposit_id uuid REFERENCES deposit_contracts(id),
    ADD COLUMN settlement_id uuid REFERENCES termination_records(id),
    ADD COLUMN transfer_id uuid,
    ADD COLUMN adjusts_id uuid REFERENCES cash_entries(id),
    ADD COLUMN adjusted_payment_id uuid REFERENCES payments(id),
    ADD CONSTRAINT cash_transfer_link CHECK ((origin='INTERNAL_TRANSFER') = (transfer_id IS NOT NULL)),
    ADD COLUMN correction_kind varchar(12) CHECK (correction_kind IN ('REVERSAL','REPLACEMENT')),
    ADD CONSTRAINT cash_adjustment_pair CHECK ((adjusts_id IS NULL) = (correction_kind IS NULL)),
    DROP CONSTRAINT cash_entries_origin_check,
    ADD CONSTRAINT cash_entries_origin_check CHECK (origin IN
        ('INVOICE_PAYMENT','DEPOSIT_RECEIPT','DEPOSIT_REFUND','MANUAL','REVERSAL','INTERNAL_TRANSFER'));

INSERT INTO cash_categories VALUES
    ('RENT','Tiền thuê','IN',true),
    ('SERVICE','Phí dịch vụ','IN',true),
    ('DEPOSIT_RECEIPT','Nhận cọc','IN',false),
    ('DEPOSIT_REFUND','Hoàn cọc','OUT',false),
    ('OPERATING_EXPENSE','Chi vận hành','OUT',true),
    ('MAINTENANCE','Chi bảo trì','OUT',true),
    ('REPAIR','Chi sửa chữa','OUT',true),
    ('REFUND','Hoàn tiền','OUT',false),
    ('OTHER_IN','Thu khác','IN',false),
    ('OTHER_OUT','Chi khác','OUT',false);

CREATE TABLE cash_confirmation_requests (
    host_id uuid NOT NULL REFERENCES hosts(id),
    operation varchar(30) NOT NULL,
    request_key varchar(128) NOT NULL,
    request_body jsonb NOT NULL,
    entry_id uuid REFERENCES cash_entries(id),
    PRIMARY KEY (host_id,operation,request_key)
);

CREATE INDEX ix_cash_entries_host_occurred ON cash_entries(host_id,occurred_at,id);
CREATE INDEX ix_cash_entries_settlement ON cash_entries(host_id,settlement_id) WHERE settlement_id IS NOT NULL;
CREATE INDEX ix_cash_entries_deposit ON cash_entries(host_id,deposit_id) WHERE deposit_id IS NOT NULL;
CREATE INDEX ix_cash_entries_adjustment ON cash_entries(host_id,adjusts_id) WHERE adjusts_id IS NOT NULL;
CREATE UNIQUE INDEX uq_cash_entries_reversal ON cash_entries(adjusts_id) WHERE correction_kind='REVERSAL';
CREATE UNIQUE INDEX uq_cash_entries_transfer_leg ON cash_entries(transfer_id,direction) WHERE transfer_id IS NOT NULL;

CREATE OR REPLACE FUNCTION protect_original_cash_entry() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.payment_id IS NOT NULL OR OLD.confirmed_at IS NOT NULL THEN
        RAISE EXCEPTION 'Confirmed cash entries are immutable' USING ERRCODE='23514';
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;


-- Corrections preserve historical accuracy even after a source has been deactivated.
CREATE OR REPLACE FUNCTION uc40_financial_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE s funding_sources%ROWTYPE;
BEGIN
    IF TG_OP='DELETE' THEN RAISE EXCEPTION 'ck_funding_history_no_delete' USING ERRCODE='23514'; END IF;
    IF TG_OP='UPDATE' THEN
        IF ROW(NEW.id,NEW.host_id,NEW.source_id,NEW.amount) IS DISTINCT FROM ROW(OLD.id,OLD.host_id,OLD.source_id,OLD.amount) THEN
            RAISE EXCEPTION 'ck_funding_history_identity' USING ERRCODE='23514';
        END IF;
        RETURN NEW;
    END IF;
    SELECT * INTO s FROM funding_sources WHERE id=NEW.source_id FOR UPDATE;
    IF s.id IS NULL OR s.host_id<>NEW.host_id THEN
        RAISE EXCEPTION 'ck_funding_history_scope' USING ERRCODE='23514';
    END IF;
    -- Bank events remain evidence even when a source is inactive; they do not authorize a new Payment.
    IF TG_TABLE_NAME<>'bank_transfers' AND NOT s.active
       AND NOT (TG_TABLE_NAME='cash_entries' AND to_jsonb(NEW)->>'correction_kind' IS NOT NULL) THEN
        RAISE EXCEPTION 'ck_funding_source_inactive' USING ERRCODE='23514';
    END IF;
    IF TG_TABLE_NAME='bank_transfers' AND s.type<>'BANK' THEN
        RAISE EXCEPTION 'ck_funding_transfer_type' USING ERRCODE='23514';
    END IF;
    IF TG_TABLE_NAME='payments' THEN
        IF (NEW.method='CASH' AND s.type<>'CASH') OR (NEW.method='BANK_TRANSFER' AND s.type<>'BANK') THEN
            RAISE EXCEPTION 'ck_funding_payment_type' USING ERRCODE='23514';
        END IF;
        IF NEW.invoice_id IS NOT NULL AND NOT EXISTS (
            SELECT 1 FROM invoices i JOIN billing_periods p ON p.id=i.period_id
              JOIN room_tenancies t ON t.id=p.tenancy_id JOIN contracts c ON c.id=t.rental_contract_id
            WHERE i.id=NEW.invoice_id AND c.host_id=s.host_id) THEN
            RAISE EXCEPTION 'ck_funding_invoice_scope' USING ERRCODE='23514';
        END IF;
    END IF;
    UPDATE funding_sources SET history_locked=TRUE WHERE id=s.id AND NOT history_locked;
    RETURN NEW;
END $$;
