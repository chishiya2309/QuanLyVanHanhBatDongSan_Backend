-- Test-only prerequisites for legacy entities; account/auth schema is still migrated and validated by Flyway/JPA.
CREATE TABLE IF NOT EXISTS areas (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES hosts(id),
    name VARCHAR(150) NOT NULL,
    description TEXT,
    active BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ
);
CREATE TABLE IF NOT EXISTS buildings (
    id UUID PRIMARY KEY,
    area_id UUID REFERENCES areas(id),
    name VARCHAR(150) NOT NULL,
    address VARCHAR(255),
    active BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ
);
CREATE TABLE IF NOT EXISTS property_activity_records (
    id UUID PRIMARY KEY,
    area_id UUID REFERENCES areas(id),
    building_id UUID REFERENCES buildings(id),
    actor_account_id UUID REFERENCES accounts(id),
    active BOOLEAN NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL
);
