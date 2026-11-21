DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM payments p JOIN cash_entries e ON e.id=p.cash_entry_id
        WHERE p.host_id<>e.host_id OR p.source_id<>e.source_id
           OR p.status<>'CONFIRMED' OR e.origin<>'INVOICE_PAYMENT'
           OR e.direction<>'IN' OR p.amount<>e.amount
    ) OR EXISTS (
        SELECT cash_entry_id FROM payments WHERE cash_entry_id IS NOT NULL
        GROUP BY cash_entry_id HAVING count(*)>1
    ) THEN
        RAISE EXCEPTION 'Invalid legacy payment/cash entry links';
    END IF;
END $$;

CREATE TABLE cash_categories (
    code VARCHAR(40) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    direction VARCHAR(10) NOT NULL CHECK (direction IN ('IN','OUT')),
    default_affects_profit BOOLEAN NOT NULL
);
INSERT INTO cash_categories VALUES ('BUSINESS_REVENUE','Doanh thu kinh doanh','IN',true);

ALTER TABLE payments ADD COLUMN note VARCHAR(500);
ALTER TABLE cash_entries
    ADD COLUMN payment_id UUID UNIQUE REFERENCES payments(id),
    ADD COLUMN category_code VARCHAR(40) REFERENCES cash_categories(code),
    ADD COLUMN area_id UUID,
    ADD COLUMN building_id UUID,
    ADD COLUMN room_id UUID;

UPDATE cash_entries e SET payment_id=p.id, category_code='BUSINESS_REVENUE'
FROM payments p WHERE e.id=p.cash_entry_id;
ALTER TABLE payments DROP COLUMN cash_entry_id;
CREATE INDEX ix_payments_invoice_confirmed ON payments(invoice_id,host_id) WHERE status='CONFIRMED';

CREATE FUNCTION protect_original_cash_entry() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.payment_id IS NOT NULL THEN
        RAISE EXCEPTION 'Original payment cash entries are immutable' USING ERRCODE='23514';
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER immutable_original_cash_entry BEFORE UPDATE OR DELETE ON cash_entries
FOR EACH ROW EXECUTE FUNCTION protect_original_cash_entry();

CREATE TABLE cash_payment_requests (
    host_id UUID NOT NULL REFERENCES hosts(id),
    request_key VARCHAR(128) NOT NULL,
    invoice_id UUID NOT NULL REFERENCES invoices(id),
    request_body JSONB NOT NULL,
    result JSONB,
    PRIMARY KEY (host_id,request_key)
);

CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    payment_id UUID NOT NULL UNIQUE REFERENCES payments(id),
    type VARCHAR(40) NOT NULL,
    title VARCHAR(150) NOT NULL,
    body TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE notification_receipts (
    id UUID PRIMARY KEY,
    notification_id UUID NOT NULL REFERENCES notifications(id),
    customer_id UUID NOT NULL REFERENCES customers(id),
    delivered_at TIMESTAMPTZ,
    UNIQUE (notification_id,customer_id)
);
CREATE INDEX ix_notification_inbox ON notification_receipts(customer_id,delivered_at DESC,id DESC)
    WHERE delivered_at IS NOT NULL;

CREATE TABLE notification_delivery_attempts (
    receipt_id UUID NOT NULL REFERENCES notification_receipts(id),
    attempt_no INTEGER NOT NULL CHECK (attempt_no>0),
    channel VARCHAR(20) NOT NULL CHECK (channel='IN_APP'),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING','RUNNING','SUCCEEDED','FAILED')),
    scheduled_at TIMESTAMPTZ NOT NULL,
    lease_until TIMESTAMPTZ,
    PRIMARY KEY (receipt_id,attempt_no)
);
CREATE INDEX ix_notification_delivery_ready ON notification_delivery_attempts(status,scheduled_at,lease_until)
    WHERE status IN ('PENDING','RUNNING');


CREATE VIEW funding_source_balances AS
SELECT s.id AS source_id,s.host_id,
    coalesce(sum(CASE WHEN e.direction='IN' THEN e.amount ELSE -e.amount END),0) AS available_balance
FROM funding_sources s LEFT JOIN cash_entries e ON e.source_id=s.id AND e.host_id=s.host_id
GROUP BY s.id,s.host_id;
