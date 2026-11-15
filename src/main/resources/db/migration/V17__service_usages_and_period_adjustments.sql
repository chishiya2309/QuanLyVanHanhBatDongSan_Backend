-- V17: UC38 - Ghi nhận số lượng, phí và giảm trừ theo kỳ
CREATE TABLE service_usages (
    id UUID PRIMARY KEY,
    period_id UUID NOT NULL REFERENCES billing_periods(id),
    room_service_id UUID NOT NULL REFERENCES room_service_configs(id),
    quantity NUMERIC NULL,
    manual_amount BIGINT NULL,
    recorded_by UUID NOT NULL REFERENCES accounts(id),
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_service_usage_period_service UNIQUE (period_id, room_service_id),
    CONSTRAINT chk_service_usage_exclusive_data CHECK (
        (quantity IS NOT NULL AND manual_amount IS NULL) OR 
        (quantity IS NULL AND manual_amount IS NOT NULL)
    ),
    CONSTRAINT chk_service_usage_positive_quantity CHECK (
        quantity IS NULL OR (quantity >= 0 AND quantity NOT IN ('NaN'::numeric, 'Infinity'::numeric))
    ),
    CONSTRAINT chk_service_usage_positive_amount CHECK (
        manual_amount IS NULL OR manual_amount >= 0
    )
);

CREATE INDEX ix_service_usages_period ON service_usages(period_id);
CREATE INDEX ix_service_usages_room_service ON service_usages(room_service_id);

CREATE TABLE period_adjustments (
    id UUID PRIMARY KEY,
    period_id UUID NOT NULL REFERENCES billing_periods(id),
    type VARCHAR(50) NOT NULL CHECK (type IN ('FEE', 'DISCOUNT')),
    description VARCHAR(500) NOT NULL CHECK (trim(description) <> ''),
    amount BIGINT NOT NULL CHECK (amount >= 0),
    recorded_by UUID NOT NULL REFERENCES accounts(id),
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX ix_period_adjustments_period ON period_adjustments(period_id);

-- Trigger guard for service_usages
CREATE OR REPLACE FUNCTION uc38_service_usage_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    p billing_periods%ROWTYPE;
    cfg room_service_configs%ROWTYPE;
    cat catalog_services%ROWTYPE;
    t room_tenancies%ROWTYPE;
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        RAISE EXCEPTION 'UC38: ServiceUsage records are immutable' USING ERRCODE='23514';
    END IF;

    SELECT * INTO p FROM billing_periods WHERE id = NEW.period_id FOR UPDATE;
    IF p.id IS NULL THEN
        RAISE EXCEPTION 'UC38: Billing period does not exist' USING ERRCODE='23514';
    END IF;

    IF p.status <> 'OPEN' THEN
        RAISE EXCEPTION 'UC38: Period is not OPEN' USING ERRCODE='23514';
    END IF;

    IF EXISTS (SELECT 1 FROM invoices WHERE period_id = p.id AND lifecycle = 'ISSUED') THEN
        RAISE EXCEPTION 'UC38: Invoice already ISSUED for this period' USING ERRCODE='23514';
    END IF;

    SELECT * INTO t FROM room_tenancies WHERE id = p.tenancy_id;
    SELECT * INTO cfg FROM room_service_configs WHERE id = NEW.room_service_id;
    IF cfg.room_id IS DISTINCT FROM t.room_id THEN
        RAISE EXCEPTION 'UC38: Service configuration does not match period room' USING ERRCODE='23514';
    END IF;

    SELECT * INTO cat FROM catalog_services WHERE id = cfg.service_id;
    IF NEW.quantity IS NOT NULL AND cat.method <> 'QUANTITY' THEN
        RAISE EXCEPTION 'UC38: Method mismatch: quantity recorded for non-QUANTITY service' USING ERRCODE='23514';
    END IF;
    IF NEW.manual_amount IS NOT NULL AND cat.method <> 'CUSTOM' THEN
        RAISE EXCEPTION 'UC38: Method mismatch: manualAmount recorded for non-CUSTOM service' USING ERRCODE='23514';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_uc38_service_usage_guard
BEFORE INSERT OR UPDATE OR DELETE ON service_usages
FOR EACH ROW EXECUTE FUNCTION uc38_service_usage_guard();

-- Trigger guard for period_adjustments
CREATE OR REPLACE FUNCTION uc38_period_adjustment_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    p billing_periods%ROWTYPE;
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        RAISE EXCEPTION 'UC38: PeriodAdjustment records are immutable' USING ERRCODE='23514';
    END IF;

    SELECT * INTO p FROM billing_periods WHERE id = NEW.period_id FOR UPDATE;
    IF p.id IS NULL THEN
        RAISE EXCEPTION 'UC38: Billing period does not exist' USING ERRCODE='23514';
    END IF;

    IF p.status <> 'OPEN' THEN
        RAISE EXCEPTION 'UC38: Period is not OPEN' USING ERRCODE='23514';
    END IF;

    IF EXISTS (SELECT 1 FROM invoices WHERE period_id = p.id AND lifecycle = 'ISSUED') THEN
        RAISE EXCEPTION 'UC38: Invoice already ISSUED for this period' USING ERRCODE='23514';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_uc38_period_adjustment_guard
BEFORE INSERT OR UPDATE OR DELETE ON period_adjustments
FOR EACH ROW EXECUTE FUNCTION uc38_period_adjustment_guard();
