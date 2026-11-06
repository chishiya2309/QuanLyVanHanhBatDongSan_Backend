ALTER TABLE catalog_services ADD COLUMN method_locked_at TIMESTAMPTZ;
ALTER TABLE catalog_services ADD CONSTRAINT ck_catalog_method_lock_time
    CHECK (method_locked_at IS NULL OR (method_locked_at >= created_at AND method_locked_at <= updated_at));

CREATE TABLE building_service_configs (
    id UUID PRIMARY KEY,
    building_id UUID NOT NULL REFERENCES buildings(id),
    service_id UUID NOT NULL REFERENCES catalog_services(id),
    default_for_new_room BOOLEAN NOT NULL,
    initialized_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_building_service_config UNIQUE(building_id, service_id),
    CONSTRAINT ck_building_service_time CHECK(initialized_at = created_at AND updated_at >= created_at)
);
CREATE INDEX ix_building_service_catalog ON building_service_configs(service_id, building_id);

CREATE TABLE room_service_configs (
    id UUID PRIMARY KEY,
    room_id UUID NOT NULL REFERENCES rooms(id),
    service_id UUID NOT NULL REFERENCES catalog_services(id),
    applied_at TIMESTAMPTZ NOT NULL,
    default_quantity NUMERIC(19,6) NOT NULL CHECK(default_quantity >= 0),
    initialized_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_room_service_config UNIQUE(room_id, service_id),
    CONSTRAINT ck_room_service_time CHECK(applied_at = initialized_at AND initialized_at = created_at AND updated_at >= created_at)
);
CREATE INDEX ix_room_service_catalog ON room_service_configs(service_id, room_id);

ALTER TABLE service_price_revisions ALTER COLUMN service_id DROP NOT NULL;
ALTER TABLE service_price_revisions ALTER COLUMN unit_price DROP NOT NULL;
ALTER TABLE service_price_revisions ALTER COLUMN prorate DROP NOT NULL;
ALTER TABLE service_price_revisions ADD COLUMN building_service_config_id UUID REFERENCES building_service_configs(id);
ALTER TABLE service_price_revisions ADD COLUMN room_service_config_id UUID REFERENCES room_service_configs(id);
ALTER TABLE service_price_revisions ADD CONSTRAINT ck_service_prices_owner CHECK (
    num_nonnulls(service_id, building_service_config_id, room_service_config_id) = 1
);
ALTER TABLE service_price_revisions ADD CONSTRAINT ck_catalog_price_terms CHECK (
    service_id IS NULL OR (unit_price IS NOT NULL AND prorate IS NOT NULL)
);
-- The existing exclusion constraint continues to protect catalog owners; NULL owners
-- do not conflict. Separate constraints keep UUID namespaces independent.
ALTER TABLE service_price_revisions ADD CONSTRAINT ex_building_prices_no_overlap EXCLUDE USING gist (
    building_service_config_id WITH =, tstzrange(effective_from,effective_to,'[)') WITH &&
) WHERE (building_service_config_id IS NOT NULL);
ALTER TABLE service_price_revisions ADD CONSTRAINT ex_room_prices_no_overlap EXCLUDE USING gist (
    room_service_config_id WITH =, tstzrange(effective_from,effective_to,'[)') WITH &&
) WHERE (room_service_config_id IS NOT NULL);
CREATE INDEX ix_building_prices_history ON service_price_revisions(building_service_config_id,effective_from,id)
    WHERE building_service_config_id IS NOT NULL;
CREATE INDEX ix_room_prices_history ON service_price_revisions(room_service_config_id,effective_from,id)
    WHERE room_service_config_id IS NOT NULL;
