-- Adopt the existing property entities without replacing legacy tables or their data.
CREATE TABLE IF NOT EXISTS areas (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES hosts(id),
    name VARCHAR(150) NOT NULL,
    description TEXT,
    active BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_area_host_id ON areas(host_id);

CREATE TABLE IF NOT EXISTS buildings (
    id UUID PRIMARY KEY,
    area_id UUID REFERENCES areas(id),
    name VARCHAR(150) NOT NULL,
    address VARCHAR(255),
    active BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_building_area_id ON buildings(area_id);

CREATE TABLE IF NOT EXISTS property_activity_records (
    id UUID PRIMARY KEY,
    area_id UUID REFERENCES areas(id),
    building_id UUID REFERENCES buildings(id),
    actor_account_id UUID REFERENCES accounts(id),
    active BOOLEAN NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS floors (
    id UUID PRIMARY KEY,
    building_id UUID NOT NULL REFERENCES buildings(id),
    name VARCHAR(100) NOT NULL,
    level INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    CONSTRAINT uk_floor_building_level UNIQUE (building_id, level)
);
CREATE INDEX IF NOT EXISTS idx_floor_building_id ON floors(building_id);

CREATE TABLE IF NOT EXISTS rooms (
    id UUID PRIMARY KEY,
    floor_id UUID NOT NULL REFERENCES floors(id),
    code VARCHAR(50) NOT NULL,
    name VARCHAR(150) NOT NULL,
    area NUMERIC(10,2) NOT NULL,
    default_rent NUMERIC(18,2) NOT NULL,
    default_deposit NUMERIC(18,2) NOT NULL,
    maintenance BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    CONSTRAINT uk_room_floor_code UNIQUE (floor_id, code)
);
CREATE INDEX IF NOT EXISTS idx_room_floor_id ON rooms(floor_id);

CREATE TABLE IF NOT EXISTS room_state_records (
    id UUID PRIMARY KEY,
    room_id UUID NOT NULL REFERENCES rooms(id),
    from_status VARCHAR(30) NOT NULL,
    to_status VARCHAR(30) NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL,
    reason VARCHAR(255),
    actor_account_id UUID REFERENCES accounts(id)
);
CREATE INDEX IF NOT EXISTS idx_room_state_room_id ON room_state_records(room_id);
CREATE INDEX IF NOT EXISTS idx_room_state_changed_at ON room_state_records(changed_at);
