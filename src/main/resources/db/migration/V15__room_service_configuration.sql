ALTER TABLE room_service_configs ADD COLUMN application_source VARCHAR(32);

-- Before UC36 the sole application writer was UC20's new-room default writer.
-- Require its observable creation evidence; never guess origin from today's price
-- or today's default_for_new_room flag (both can have changed).
UPDATE room_service_configs c SET application_source = 'BUILDING_INHERITED'
FROM rooms r, floors f
WHERE c.room_id = r.id AND r.floor_id = f.id AND c.applied_at = r.created_at
  AND EXISTS (
      SELECT 1 FROM building_service_configs b
      JOIN service_price_revisions p ON p.building_service_config_id = b.id
      WHERE b.building_id = f.building_id AND b.service_id = c.service_id
        AND b.initialized_at <= c.applied_at AND p.enabled
        AND p.effective_from <= c.applied_at
        AND (p.effective_to IS NULL OR c.applied_at < p.effective_to))
  AND EXISTS (
      SELECT 1 FROM service_price_revisions p WHERE p.room_service_config_id = c.id
        AND p.effective_from = c.initialized_at AND p.enabled
        AND p.unit_price IS NULL AND p.prorate IS NULL);

DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM room_service_configs WHERE application_source IS NULL) THEN
        RAISE EXCEPTION 'UC36: cannot prove legacy room service origin; verify application history before upgrading';
    END IF;
END $$;

ALTER TABLE room_service_configs ALTER COLUMN application_source SET NOT NULL;
ALTER TABLE room_service_configs ADD CONSTRAINT ck_room_service_source
    CHECK (application_source IN ('BUILDING_INHERITED', 'ROOM_PRIVATE'));
