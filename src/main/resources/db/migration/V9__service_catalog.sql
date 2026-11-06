CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE catalog_services (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES hosts(id),
    system_code VARCHAR(16) CHECK (system_code IN ('ELECTRICITY', 'WATER')),
    name VARCHAR(255) NOT NULL CHECK (length(btrim(name)) > 0),
    unit VARCHAR(50) NOT NULL CHECK (length(btrim(unit)) > 0),
    method VARCHAR(16) NOT NULL CHECK (method IN ('METERED', 'FIXED', 'QUANTITY', 'CUSTOM')),
    active BOOLEAN NOT NULL,
    pricing_status VARCHAR(16) NOT NULL CHECK (pricing_status IN ('UNCONFIGURED', 'CONFIGURED')),
    price_initialized_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    mutation_counter BIGINT NOT NULL DEFAULT 0 CHECK (mutation_counter >= 0),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_catalog_host_system UNIQUE (host_id, system_code),
    CONSTRAINT ck_catalog_unconfigured CHECK (
        (pricing_status = 'UNCONFIGURED' AND system_code IS NOT NULL AND NOT active AND price_initialized_at IS NULL)
        OR (pricing_status = 'CONFIGURED' AND price_initialized_at IS NOT NULL AND price_initialized_at >= created_at)
    ),
    CONSTRAINT ck_catalog_time CHECK (updated_at >= created_at)
);
CREATE INDEX ix_catalog_host_name ON catalog_services(host_id, name, id);

CREATE TABLE service_price_revisions (
    id UUID PRIMARY KEY,
    service_id UUID NOT NULL REFERENCES catalog_services(id),
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    unit_price NUMERIC(19,0) NOT NULL CHECK (unit_price >= 0),
    prorate BOOLEAN NOT NULL,
    enabled BOOLEAN NOT NULL,
    CONSTRAINT ck_service_prices_time CHECK (effective_to IS NULL OR effective_to > effective_from),
    CONSTRAINT ex_service_prices_no_overlap EXCLUDE USING gist (
        service_id WITH =,
        tstzrange(effective_from, effective_to, '[)') WITH &&
    )
);
CREATE INDEX ix_service_prices_history ON service_price_revisions(service_id, effective_from, id);

-- Existing Hosts receive definitions only. No guessed amount or artificial price history.
INSERT INTO catalog_services(id, host_id, system_code, name, unit, method, active, pricing_status, created_at, updated_at)
SELECT gen_random_uuid(), h.id, defaults.code, defaults.name, defaults.unit, 'METERED', false,
       'UNCONFIGURED', transaction_timestamp(), transaction_timestamp()
FROM hosts h CROSS JOIN (VALUES ('ELECTRICITY', 'Điện', 'kWh'), ('WATER', 'Nước', 'm³')) AS defaults(code, name, unit)
ON CONFLICT (host_id, system_code) DO NOTHING;
