ALTER TABLE period_adjustments ADD COLUMN rent_discount BOOLEAN NOT NULL DEFAULT FALSE
    CHECK (NOT rent_discount OR type='DISCOUNT');

-- A waiver is a dynamic discount. Store decisions, with no fixed money amount.
CREATE TABLE period_rent_waiver_events (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    period_id UUID NOT NULL REFERENCES billing_periods(id),
    active BOOLEAN NOT NULL,
    reason VARCHAR(500) NOT NULL CHECK (trim(reason) <> ''),
    recorded_by UUID NOT NULL REFERENCES accounts(id),
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX ix_period_rent_waiver_events_period ON period_rent_waiver_events(period_id,id DESC);

CREATE TABLE meter_reading_segments (
    reading_id UUID NOT NULL REFERENCES meter_readings(id),
    from_at TIMESTAMPTZ NOT NULL,
    to_at TIMESTAMPTZ NOT NULL,
    start_index NUMERIC NOT NULL CHECK (start_index >= 0 AND start_index NOT IN ('NaN', 'Infinity')),
    end_index NUMERIC NOT NULL CHECK (end_index >= start_index AND end_index NOT IN ('NaN', 'Infinity')),
    event VARCHAR(20) NOT NULL CHECK (event IN ('INITIAL','REPLACEMENT','RESET')),
    reason VARCHAR(500),
    confirmed_by UUID NOT NULL REFERENCES accounts(id),
    confirmed_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY(reading_id, from_at),
    CHECK (from_at < to_at),
    CHECK (event='INITIAL' OR (reason IS NOT NULL AND trim(reason) <> '')),
    EXCLUDE USING gist (reading_id WITH =, tstzrange(from_at,to_at,'[)') WITH &&)
);

CREATE FUNCTION uc49_source_period_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE p billing_periods%ROWTYPE;
BEGIN
    IF TG_TABLE_NAME='meter_reading_segments' THEN
        SELECT bp.* INTO p FROM meter_readings r JOIN billing_periods bp ON bp.id=r.period_id
        WHERE r.id=COALESCE(NEW.reading_id,OLD.reading_id) FOR UPDATE OF bp;
        IF TG_OP<>'DELETE' AND (NEW.from_at < (p.from_date::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh')
            OR NEW.to_at > (p.to_date::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh')) THEN
            RAISE EXCEPTION 'UC49: segment dates are outside the billing period' USING ERRCODE='23514';
        END IF;
    ELSE
        IF TG_OP<>'INSERT' THEN
            RAISE EXCEPTION 'UC49: rent waiver history is immutable' USING ERRCODE='23514';
        END IF;
        SELECT * INTO p FROM billing_periods WHERE id=NEW.period_id FOR UPDATE;
        IF NEW.active AND EXISTS (SELECT 1 FROM period_adjustments WHERE period_id=p.id AND rent_discount) THEN
            RAISE EXCEPTION 'UC49: another rent discount exists' USING ERRCODE='23514';
        END IF;
    END IF;
    IF p.id IS NULL OR p.status<>'OPEN' OR EXISTS (SELECT 1 FROM invoices WHERE period_id=p.id AND lifecycle='ISSUED') THEN
        RAISE EXCEPTION 'UC49: billing source is locked' USING ERRCODE='23514';
    END IF;
    RETURN COALESCE(NEW,OLD);
END $$;

CREATE TRIGGER uc49_segment_period_guard BEFORE INSERT OR UPDATE OR DELETE ON meter_reading_segments
    FOR EACH ROW EXECUTE FUNCTION uc49_source_period_guard();
CREATE TRIGGER uc49_waiver_period_guard BEFORE INSERT OR UPDATE OR DELETE ON period_rent_waiver_events
    FOR EACH ROW EXECUTE FUNCTION uc49_source_period_guard();

CREATE FUNCTION uc49_rent_discount_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.rent_discount THEN
        PERFORM id FROM billing_periods WHERE id=NEW.period_id FOR UPDATE;
        IF (SELECT active FROM period_rent_waiver_events WHERE period_id=NEW.period_id ORDER BY id DESC LIMIT 1) THEN
            RAISE EXCEPTION 'UC49: rent has already been waived' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER uc49_rent_discount_guard BEFORE INSERT ON period_adjustments
    FOR EACH ROW EXECUTE FUNCTION uc49_rent_discount_guard();

CREATE FUNCTION uc49_meter_end(reading UUID, legacy_end NUMERIC) RETURNS NUMERIC
    LANGUAGE sql STABLE AS $$
    SELECT coalesce((SELECT end_index FROM meter_reading_segments WHERE reading_id=reading ORDER BY from_at DESC LIMIT 1),legacy_end)
$$;

CREATE OR REPLACE FUNCTION uc37_reading_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE req period_meter_requirements%ROWTYPE; p billing_periods%ROWTYPE;
BEGIN
 SELECT * INTO req FROM period_meter_requirements WHERE id=NEW.requirement_id;
 SELECT * INTO p FROM billing_periods WHERE id=NEW.period_id FOR UPDATE;
 IF p.status<>'OPEN' OR EXISTS(SELECT 1 FROM invoices WHERE period_id=p.id AND lifecycle='ISSUED')
 OR req.period_id IS DISTINCT FROM NEW.period_id OR req.room_service_id IS DISTINCT FROM NEW.room_service_id THEN
   RAISE EXCEPTION 'UC37: reading context is locked or invalid' USING ERRCODE='23514';
 END IF;
 IF TG_OP='UPDATE' AND (NEW.requirement_id,NEW.period_id,NEW.room_service_id,NEW.source,NEW.source_reading_id,NEW.source_snapshot_id) IS DISTINCT FROM (OLD.requirement_id,OLD.period_id,OLD.room_service_id,OLD.source,OLD.source_reading_id,OLD.source_snapshot_id) THEN
   RAISE EXCEPTION 'UC37: reading provenance is immutable' USING ERRCODE='23514';
 END IF;
 IF NEW.source='PREVIOUS_READING' AND NOT EXISTS(SELECT 1 FROM meter_readings r WHERE r.id=NEW.source_reading_id AND r.requirement_id=req.previous_requirement_id AND uc49_meter_end(r.id,r.end_index)=NEW.start_index)
 OR NEW.source='HANDOVER' AND NOT EXISTS(SELECT 1 FROM meter_snapshots s JOIN handover_reports h ON h.id=s.report_id WHERE s.id=NEW.source_snapshot_id AND s.room_service_id=NEW.room_service_id AND h.tenancy_id=p.tenancy_id AND h.confirmed AND h.type='MOVE_IN' AND s.index_value=NEW.start_index)
 OR NEW.source<>'PREVIOUS_READING' AND NOT req.initial_period THEN
   RAISE EXCEPTION 'UC37: invalid reading source' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION uc37_continuity_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE parent_id UUID;
BEGIN
 IF TG_TABLE_NAME='meter_reading_segments' THEN
   parent_id=coalesce(NEW.reading_id,OLD.reading_id);
 ELSE
   parent_id=NEW.id;
 END IF;
 IF EXISTS(SELECT 1 FROM meter_readings child JOIN meter_readings parent ON parent.id=child.source_reading_id
   WHERE parent.id=parent_id AND child.start_index<>uc49_meter_end(parent.id,parent.end_index)) THEN
   RAISE EXCEPTION 'UC37: dependent reading is discontinuous' USING ERRCODE='23514';
 END IF;
 RETURN COALESCE(NEW,OLD);
END $$;
CREATE CONSTRAINT TRIGGER uc49_segment_continuity_guard AFTER INSERT OR UPDATE OR DELETE ON meter_reading_segments
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION uc37_continuity_guard();
