-- Allow sealing final billing period after early contract termination when from_date < tenancy.to_date
CREATE OR REPLACE FUNCTION uc37_period_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE t room_tenancies%ROWTYPE; owner_id UUID; room_owner UUID; contract_status VARCHAR;
BEGIN
 IF TG_OP='UPDATE' AND OLD.status='SEALED' THEN
   RAISE EXCEPTION 'UC37: sealed period is immutable' USING ERRCODE='23514';
 END IF;
 SELECT * INTO t FROM room_tenancies WHERE id=NEW.tenancy_id;
 SELECT c.host_id, rc.status INTO owner_id, contract_status
 FROM contracts c
 LEFT JOIN rental_contracts rc ON rc.id = c.id
 WHERE c.id = t.rental_contract_id;
 SELECT a.host_id INTO room_owner FROM rooms r JOIN floors f ON f.id=r.floor_id JOIN buildings b ON b.id=f.building_id JOIN areas a ON a.id=b.area_id WHERE r.id=t.room_id;
 IF owner_id IS DISTINCT FROM room_owner
    OR NEW.from_date < t.from_date
    OR (t.to_date IS NOT NULL AND (
        CASE WHEN contract_status = 'ACTIVE' THEN NEW.to_date > t.to_date
             ELSE NEW.from_date >= t.to_date
        END)) THEN
   RAISE EXCEPTION 'UC37: invalid tenancy period' USING ERRCODE='23514';
 END IF;
 IF TG_OP='UPDATE' AND (NEW.tenancy_id,NEW.from_date,NEW.to_date,NEW.cycle_start,NEW.cycle_end) IS DISTINCT FROM (OLD.tenancy_id,OLD.from_date,OLD.to_date,OLD.cycle_start,OLD.cycle_end) THEN
   RAISE EXCEPTION 'UC37: registered period context is immutable' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END $$;
