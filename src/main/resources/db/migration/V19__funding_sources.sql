-- UC40. Supported subset of VietQR's bank directory, retrieved 2026-11-15.
-- Source: https://api.vietqr.io/v2/banks . No outbound dependency at request time.
CREATE TABLE supported_banks (
    bank_code VARCHAR(30) PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    reference_url VARCHAR(255) NOT NULL
);
INSERT INTO supported_banks(bank_code,name,reference_url) VALUES
 ('VCB','Ngân hàng TMCP Ngoại thương Việt Nam','https://api.vietqr.io/v2/banks'),
 ('ICB','Ngân hàng TMCP Công thương Việt Nam','https://api.vietqr.io/v2/banks'),
 ('BIDV','Ngân hàng TMCP Đầu tư và Phát triển Việt Nam','https://api.vietqr.io/v2/banks'),
 ('VBA','Ngân hàng Nông nghiệp và Phát triển Nông thôn Việt Nam','https://api.vietqr.io/v2/banks'),
 ('MB','Ngân hàng TMCP Quân đội','https://api.vietqr.io/v2/banks'),
 ('TCB','Ngân hàng TMCP Kỹ thương Việt Nam','https://api.vietqr.io/v2/banks'),
 ('ACB','Ngân hàng TMCP Á Châu','https://api.vietqr.io/v2/banks'),
 ('VPB','Ngân hàng TMCP Việt Nam Thịnh Vượng','https://api.vietqr.io/v2/banks'),
 ('TPB','Ngân hàng TMCP Tiên Phong','https://api.vietqr.io/v2/banks'),
 ('OCB','Ngân hàng TMCP Phương Đông','https://api.vietqr.io/v2/banks'),
 ('HDB','Ngân hàng TMCP Phát triển Thành phố Hồ Chí Minh','https://api.vietqr.io/v2/banks'),
 ('VIB','Ngân hàng TMCP Quốc tế Việt Nam','https://api.vietqr.io/v2/banks');

CREATE TABLE funding_sources (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES hosts(id),
    name VARCHAR(100) NOT NULL CHECK (length(btrim(name)) BETWEEN 1 AND 100),
    -- Explicit Unicode case mapping also works when the cluster was initialized with locale C.
    name_key VARCHAR(200) NOT NULL CHECK (name_key=lower(btrim(name) COLLATE pg_unicode_fast)),
    type VARCHAR(10) NOT NULL CHECK (type IN ('CASH','BANK')),
    bank_code VARCHAR(30) REFERENCES supported_banks(bank_code),
    account_number VARCHAR(25),
    account_holder VARCHAR(255),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version>=0),
    policy_version BIGINT NOT NULL DEFAULT 0 CHECK (policy_version>=0),
    history_locked BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT uk_funding_host_name UNIQUE(host_id,name_key),
    CONSTRAINT uk_funding_host_bank_account UNIQUE(host_id,bank_code,account_number),
    CONSTRAINT ck_funding_bank_details CHECK (
      (type='CASH' AND bank_code IS NULL AND account_number IS NULL AND account_holder IS NULL)
      OR (type='BANK' AND bank_code IS NOT NULL AND account_number IS NOT NULL AND account_holder IS NOT NULL
          AND account_number ~ '^[0-9]{6,25}$' AND length(btrim(account_holder))>0))
);
CREATE INDEX ix_funding_host_active ON funding_sources(host_id,active);

-- Minimal persistence for UC40 dependencies. Their write workflows/APIs are out of scope.
CREATE TABLE payments (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES hosts(id),
    source_id UUID NOT NULL REFERENCES funding_sources(id),
    invoice_id UUID REFERENCES invoices(id),
    amount BIGINT NOT NULL CHECK(amount>=0),
    method VARCHAR(20) NOT NULL CHECK(method IN ('CASH','BANK_TRANSFER')),
    status VARCHAR(20) NOT NULL CHECK(status IN ('PENDING','CONFIRMED','VOIDED')),
    paid_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_payments_source ON payments(source_id);
CREATE TABLE cash_entries (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES hosts(id),
    source_id UUID NOT NULL REFERENCES funding_sources(id),
    amount BIGINT NOT NULL CHECK(amount>=0),
    direction VARCHAR(10) NOT NULL CHECK(direction IN ('IN','OUT')),
    origin VARCHAR(30) NOT NULL CHECK(origin IN ('INVOICE_PAYMENT','DEPOSIT_RECEIPT','DEPOSIT_REFUND','MANUAL','REVERSAL')),
    affects_profit BOOLEAN NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    note VARCHAR(500)
);
CREATE INDEX ix_cash_entries_source ON cash_entries(source_id);
CREATE TABLE bank_transfers (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES hosts(id),
    source_id UUID NOT NULL REFERENCES funding_sources(id),
    amount BIGINT NOT NULL CHECK(amount>=0),
    external_id VARCHAR(255) NOT NULL,
    provider VARCHAR(50) NOT NULL,
    direction VARCHAR(10) NOT NULL CHECK(direction IN ('IN','OUT')),
    status VARCHAR(30) NOT NULL CHECK(status IN ('RECEIVED','MATCHED','NEEDS_REVIEW','DISMISSED')),
    content VARCHAR(1000),
    occurred_at TIMESTAMPTZ NOT NULL,
    received_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_bank_transfer_external UNIQUE(source_id,provider,external_id)
);
CREATE INDEX ix_bank_transfers_source ON bank_transfers(source_id);
CREATE TABLE room_payment_policies (
    room_id UUID PRIMARY KEY REFERENCES rooms(id),
    host_id UUID NOT NULL REFERENCES hosts(id),
    allow_cash BOOLEAN NOT NULL,
    allow_transfer BOOLEAN NOT NULL,
    cash_default_id UUID REFERENCES funding_sources(id),
    bank_default_id UUID REFERENCES funding_sources(id),
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX ix_room_policy_cash ON room_payment_policies(cash_default_id);
CREATE INDEX ix_room_policy_bank ON room_payment_policies(bank_default_id);

CREATE FUNCTION uc40_source_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP='DELETE' THEN
        RAISE EXCEPTION 'ck_funding_no_delete' USING ERRCODE='23514';
    END IF;
    NEW.name := btrim(NEW.name);
    NEW.name_key := lower(NEW.name COLLATE pg_unicode_fast);
    IF TG_OP='UPDATE' THEN
        IF NEW.id<>OLD.id OR NEW.host_id<>OLD.host_id OR NEW.type<>OLD.type THEN
            RAISE EXCEPTION 'ck_funding_identity_immutable' USING ERRCODE='23514';
        END IF;
        IF OLD.history_locked AND NOT NEW.history_locked THEN
            RAISE EXCEPTION 'ck_funding_history_immutable' USING ERRCODE='23514';
        END IF;
        IF OLD.history_locked AND ROW(NEW.bank_code,NEW.account_number,NEW.account_holder)
              IS DISTINCT FROM ROW(OLD.bank_code,OLD.account_number,OLD.account_holder) THEN
            RAISE EXCEPTION 'ck_funding_bank_locked' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_uc40_source BEFORE INSERT OR UPDATE OR DELETE ON funding_sources
FOR EACH ROW EXECUTE FUNCTION uc40_source_guard();

-- Every first financial insert writes/locks its parent, serializing against bank edits.
-- history_locked is durable even if a future privileged maintenance process archives history.
CREATE FUNCTION uc40_financial_guard() RETURNS trigger LANGUAGE plpgsql AS $$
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
    IF TG_TABLE_NAME<>'bank_transfers' AND NOT s.active THEN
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
CREATE TRIGGER trg_uc40_payment BEFORE INSERT OR UPDATE OR DELETE ON payments FOR EACH ROW EXECUTE FUNCTION uc40_financial_guard();
CREATE TRIGGER trg_uc40_cash BEFORE INSERT OR UPDATE OR DELETE ON cash_entries FOR EACH ROW EXECUTE FUNCTION uc40_financial_guard();
CREATE TRIGGER trg_uc40_transfer BEFORE INSERT OR UPDATE OR DELETE ON bank_transfers FOR EACH ROW EXECUTE FUNCTION uc40_financial_guard();

-- Policy writers lock every old/new source in UUID order and bump a monotonic revision.
-- The status service holds the same parent lock through final validation and commit.
CREATE FUNCTION uc40_policy_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE ids UUID[]; source funding_sources%ROWTYPE; owner UUID; target UUID;
BEGIN
    IF TG_OP='INSERT' THEN ids:=ARRAY[NEW.cash_default_id,NEW.bank_default_id];
    ELSIF TG_OP='DELETE' THEN ids:=ARRAY[OLD.cash_default_id,OLD.bank_default_id];
    ELSE ids:=ARRAY[OLD.cash_default_id,OLD.bank_default_id,NEW.cash_default_id,NEW.bank_default_id]; END IF;
    PERFORM id FROM funding_sources WHERE id=ANY(ids) ORDER BY id FOR UPDATE;
    IF TG_OP<>'DELETE' THEN
        IF TG_OP='UPDATE' AND (NEW.room_id<>OLD.room_id OR NEW.host_id<>OLD.host_id) THEN
            RAISE EXCEPTION 'ck_funding_policy_identity' USING ERRCODE='23514';
        END IF;
        SELECT a.host_id INTO owner FROM rooms r JOIN floors f ON f.id=r.floor_id
          JOIN buildings b ON b.id=f.building_id JOIN areas a ON a.id=b.area_id WHERE r.id=NEW.room_id;
        IF owner IS NULL OR owner<>NEW.host_id THEN
            RAISE EXCEPTION 'ck_funding_policy_scope' USING ERRCODE='23514';
        END IF;
        FOREACH target IN ARRAY ARRAY[NEW.cash_default_id,NEW.bank_default_id] LOOP
            IF target IS NULL THEN CONTINUE; END IF;
            SELECT * INTO source FROM funding_sources WHERE id=target;
            IF source.id IS NULL OR source.host_id<>owner
                OR (target=NEW.cash_default_id AND source.type<>'CASH')
                OR (target=NEW.bank_default_id AND source.type<>'BANK') THEN
                RAISE EXCEPTION 'ck_funding_policy_source' USING ERRCODE='23514';
            END IF;
            IF NOT source.active AND (TG_OP='INSERT' OR
                (target IS DISTINCT FROM OLD.cash_default_id AND target IS DISTINCT FROM OLD.bank_default_id)) THEN
                RAISE EXCEPTION 'ck_funding_source_inactive' USING ERRCODE='23514';
            END IF;
        END LOOP;
    END IF;
    UPDATE funding_sources SET policy_version=policy_version+1 WHERE id=ANY(ids);
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_uc40_policy BEFORE INSERT OR UPDATE OR DELETE ON room_payment_policies
FOR EACH ROW EXECUTE FUNCTION uc40_policy_guard();
