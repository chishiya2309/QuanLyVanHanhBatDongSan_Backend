CREATE TABLE billing_periods (
 id UUID PRIMARY KEY, tenancy_id UUID NOT NULL REFERENCES room_tenancies(id),
 from_date DATE NOT NULL, to_date DATE NOT NULL, cycle_start DATE NOT NULL, cycle_end DATE NOT NULL,
 status VARCHAR(255) NOT NULL CHECK(status IN ('OPEN','SEALED')), version BIGINT NOT NULL DEFAULT 0,
 CHECK(cycle_start <= from_date AND from_date < to_date AND to_date <= cycle_end),
 UNIQUE(tenancy_id,from_date,to_date),
 EXCLUDE USING gist (tenancy_id WITH =, daterange(from_date,to_date,'[)') WITH &&)
);
CREATE TABLE period_meter_requirements (
 id UUID PRIMARY KEY, period_id UUID NOT NULL REFERENCES billing_periods(id),
 room_service_id UUID NOT NULL REFERENCES room_service_configs(id),
 previous_requirement_id UUID REFERENCES period_meter_requirements(id),
 initial_period BOOLEAN NOT NULL, basis_at TIMESTAMPTZ NOT NULL,
 room_revision_id UUID NOT NULL REFERENCES service_price_revisions(id),
 service_name VARCHAR(255) NOT NULL, unit VARCHAR(255) NOT NULL,
 method VARCHAR(255) NOT NULL CHECK(method='METERED'), version BIGINT NOT NULL DEFAULT 0,
 UNIQUE(period_id,room_service_id),
 CHECK((initial_period AND previous_requirement_id IS NULL) OR (NOT initial_period AND previous_requirement_id IS NOT NULL))
);
CREATE INDEX ix_meter_requirement_previous ON period_meter_requirements(previous_requirement_id);
CREATE TABLE invoices (
 id UUID PRIMARY KEY, period_id UUID NOT NULL UNIQUE REFERENCES billing_periods(id),
 lifecycle VARCHAR(255) NOT NULL CHECK(lifecycle IN ('DRAFT','ISSUED')),
 issued_at TIMESTAMPTZ, version BIGINT NOT NULL DEFAULT 0,
 CHECK((lifecycle='DRAFT' AND issued_at IS NULL) OR (lifecycle='ISSUED' AND issued_at IS NOT NULL))
);
CREATE TABLE handover_reports (
 id UUID PRIMARY KEY, tenancy_id UUID NOT NULL REFERENCES room_tenancies(id),
 type VARCHAR(255) NOT NULL CHECK(type IN ('MOVE_IN','MOVE_OUT')), confirmed BOOLEAN NOT NULL,
 occurred_at TIMESTAMPTZ NOT NULL, version BIGINT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uk_confirmed_move_in ON handover_reports(tenancy_id) WHERE confirmed AND type='MOVE_IN';
CREATE TABLE meter_snapshots (
 id UUID PRIMARY KEY, report_id UUID NOT NULL REFERENCES handover_reports(id),
 room_service_id UUID NOT NULL REFERENCES room_service_configs(id), index_value NUMERIC NOT NULL,
 recorded_at TIMESTAMPTZ NOT NULL, UNIQUE(report_id,room_service_id),
 CHECK(index_value>=0 AND index_value NOT IN ('NaN'::numeric,'Infinity'::numeric))
);
CREATE TABLE meter_readings (
 id UUID PRIMARY KEY, requirement_id UUID NOT NULL UNIQUE REFERENCES period_meter_requirements(id),
 period_id UUID NOT NULL REFERENCES billing_periods(id), room_service_id UUID NOT NULL REFERENCES room_service_configs(id),
 start_index NUMERIC NOT NULL, end_index NUMERIC NOT NULL,
 source VARCHAR(255) NOT NULL CHECK(source IN ('PREVIOUS_READING','HANDOVER','HOST_CONFIRMED')),
 source_reading_id UUID REFERENCES meter_readings(id), source_snapshot_id UUID REFERENCES meter_snapshots(id),
 recorded_by UUID NOT NULL REFERENCES accounts(id), recorded_at TIMESTAMPTZ NOT NULL,
 version BIGINT NOT NULL DEFAULT 0, CONSTRAINT uk_meter_period_service UNIQUE(period_id,room_service_id),
 CHECK(start_index>=0 AND end_index>=start_index AND end_index NOT IN ('NaN'::numeric,'Infinity'::numeric)),
 CHECK((source='PREVIOUS_READING' AND source_reading_id IS NOT NULL AND source_snapshot_id IS NULL)
    OR (source='HANDOVER' AND source_reading_id IS NULL AND source_snapshot_id IS NOT NULL)
    OR (source='HOST_CONFIRMED' AND source_reading_id IS NULL AND source_snapshot_id IS NULL))
);
-- Every invoice writer locks the stable period row, including an INSERT where no invoice exists yet.
CREATE FUNCTION uc37_invoice_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 PERFORM 1 FROM billing_periods WHERE id=COALESCE(NEW.period_id,OLD.period_id) FOR UPDATE;
 IF TG_OP <> 'INSERT' AND OLD.lifecycle='ISSUED' THEN
   RAISE EXCEPTION 'UC37: issued invoice is immutable' USING ERRCODE='23514';
 END IF;
 IF TG_OP='UPDATE' AND NEW.period_id<>OLD.period_id THEN
   RAISE EXCEPTION 'UC37: invoice period is immutable' USING ERRCODE='23514';
 END IF;
 RETURN COALESCE(NEW,OLD);
END $$;
CREATE TRIGGER uc37_invoice_guard BEFORE INSERT OR UPDATE OR DELETE ON invoices FOR EACH ROW EXECUTE FUNCTION uc37_invoice_guard();

CREATE FUNCTION uc37_period_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE t room_tenancies%ROWTYPE; owner_id UUID; room_owner UUID;
BEGIN
 IF TG_OP='UPDATE' AND OLD.status='SEALED' THEN
   RAISE EXCEPTION 'UC37: sealed period is immutable' USING ERRCODE='23514';
 END IF;
 SELECT * INTO t FROM room_tenancies WHERE id=NEW.tenancy_id;
 SELECT host_id INTO owner_id FROM contracts WHERE id=t.rental_contract_id;
 SELECT a.host_id INTO room_owner FROM rooms r JOIN floors f ON f.id=r.floor_id JOIN buildings b ON b.id=f.building_id JOIN areas a ON a.id=b.area_id WHERE r.id=t.room_id;
 IF owner_id IS DISTINCT FROM room_owner OR NEW.from_date<t.from_date OR (t.to_date IS NOT NULL AND NEW.to_date>t.to_date) THEN
   RAISE EXCEPTION 'UC37: invalid tenancy period' USING ERRCODE='23514';
 END IF;
 IF TG_OP='UPDATE' AND (NEW.tenancy_id,NEW.from_date,NEW.to_date,NEW.cycle_start,NEW.cycle_end) IS DISTINCT FROM (OLD.tenancy_id,OLD.from_date,OLD.to_date,OLD.cycle_start,OLD.cycle_end) THEN
   RAISE EXCEPTION 'UC37: registered period context is immutable' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER uc37_period_guard BEFORE INSERT OR UPDATE ON billing_periods FOR EACH ROW EXECUTE FUNCTION uc37_period_guard();

CREATE FUNCTION uc37_requirement_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE p billing_periods%ROWTYPE; prev billing_periods%ROWTYPE; room_id UUID; service_room UUID; owner_id UUID; service_owner UUID;
BEGIN
 IF TG_OP='UPDATE' THEN RAISE EXCEPTION 'UC37: period evidence is immutable' USING ERRCODE='23514'; END IF;
 SELECT * INTO p FROM billing_periods WHERE id=NEW.period_id FOR UPDATE;
 SELECT t.room_id,c.host_id INTO room_id,owner_id FROM room_tenancies t JOIN contracts c ON c.id=t.rental_contract_id WHERE t.id=p.tenancy_id;
 SELECT c.room_id,s.host_id INTO service_room,service_owner FROM room_service_configs c JOIN catalog_services s ON s.id=c.service_id WHERE c.id=NEW.room_service_id;
 IF p.status<>'OPEN' OR EXISTS(SELECT 1 FROM invoices WHERE period_id=p.id AND lifecycle='ISSUED')
 OR room_id IS DISTINCT FROM service_room OR owner_id IS DISTINCT FROM service_owner
 OR NOT EXISTS(SELECT 1 FROM service_price_revisions r WHERE r.id=NEW.room_revision_id AND r.room_service_config_id=NEW.room_service_id AND r.enabled AND r.effective_from<=NEW.basis_at AND (r.effective_to IS NULL OR NEW.basis_at<r.effective_to)) THEN
   RAISE EXCEPTION 'UC37: invalid obligation evidence' USING ERRCODE='23514';
 END IF;
 IF NEW.previous_requirement_id IS NOT NULL THEN
   SELECT b.* INTO prev FROM period_meter_requirements m JOIN billing_periods b ON b.id=m.period_id WHERE m.id=NEW.previous_requirement_id AND m.room_service_id=NEW.room_service_id;
   IF prev.id IS NULL OR prev.tenancy_id<>p.tenancy_id OR prev.to_date>p.from_date THEN
     RAISE EXCEPTION 'UC37: invalid measurement chain' USING ERRCODE='23514';
   END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER uc37_requirement_guard BEFORE INSERT OR UPDATE ON period_meter_requirements FOR EACH ROW EXECUTE FUNCTION uc37_requirement_guard();

CREATE FUNCTION uc37_reading_guard() RETURNS trigger LANGUAGE plpgsql AS $$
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
 IF NEW.source='PREVIOUS_READING' AND NOT EXISTS(SELECT 1 FROM meter_readings r WHERE r.id=NEW.source_reading_id AND r.requirement_id=req.previous_requirement_id AND r.end_index=NEW.start_index)
 OR NEW.source='HANDOVER' AND NOT EXISTS(SELECT 1 FROM meter_snapshots s JOIN handover_reports h ON h.id=s.report_id WHERE s.id=NEW.source_snapshot_id AND s.room_service_id=NEW.room_service_id AND h.tenancy_id=p.tenancy_id AND h.confirmed AND h.type='MOVE_IN' AND s.index_value=NEW.start_index)
 OR NEW.source<>'PREVIOUS_READING' AND NOT req.initial_period THEN
   RAISE EXCEPTION 'UC37: invalid reading source' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER uc37_reading_guard BEFORE INSERT OR UPDATE ON meter_readings FOR EACH ROW EXECUTE FUNCTION uc37_reading_guard();

CREATE FUNCTION uc37_snapshot_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE h handover_reports%ROWTYPE; service_room UUID; tenancy_room UUID;
BEGIN
 SELECT * INTO h FROM handover_reports WHERE id=COALESCE(NEW.report_id,OLD.report_id) FOR UPDATE;
 IF h.confirmed THEN RAISE EXCEPTION 'UC37: confirmed snapshot is immutable' USING ERRCODE='23514'; END IF;
 IF TG_OP<>'DELETE' THEN
   SELECT room_id INTO service_room FROM room_service_configs WHERE id=NEW.room_service_id;
   SELECT room_id INTO tenancy_room FROM room_tenancies WHERE id=h.tenancy_id;
   IF service_room IS DISTINCT FROM tenancy_room THEN RAISE EXCEPTION 'UC37: invalid snapshot room' USING ERRCODE='23514'; END IF;
 END IF;
 RETURN COALESCE(NEW,OLD);
END $$;
CREATE TRIGGER uc37_snapshot_guard BEFORE INSERT OR UPDATE OR DELETE ON meter_snapshots FOR EACH ROW EXECUTE FUNCTION uc37_snapshot_guard();
CREATE FUNCTION uc37_handover_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF OLD.confirmed THEN RAISE EXCEPTION 'UC37: confirmed handover is immutable' USING ERRCODE='23514'; END IF;
 IF NEW.tenancy_id<>OLD.tenancy_id THEN RAISE EXCEPTION 'UC37: handover tenancy is immutable' USING ERRCODE='23514'; END IF;
 IF NEW.confirmed THEN
   PERFORM id FROM billing_periods WHERE tenancy_id=NEW.tenancy_id ORDER BY id FOR UPDATE;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER uc37_handover_guard BEFORE UPDATE ON handover_reports FOR EACH ROW EXECUTE FUNCTION uc37_handover_guard();

-- Check the final committed chain, permitting the parent and inherited child start to change atomically.
CREATE FUNCTION uc37_continuity_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF EXISTS(SELECT 1 FROM meter_readings child JOIN meter_readings parent ON parent.id=child.source_reading_id
   WHERE parent.id=NEW.id AND child.start_index<>parent.end_index) THEN
   RAISE EXCEPTION 'UC37: dependent reading is discontinuous' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END $$;
CREATE CONSTRAINT TRIGGER uc37_continuity_guard AFTER INSERT OR UPDATE ON meter_readings
 DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION uc37_continuity_guard();
