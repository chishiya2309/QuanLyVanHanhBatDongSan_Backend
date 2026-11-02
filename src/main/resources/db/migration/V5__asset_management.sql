CREATE TABLE assets (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES hosts(id),
    name VARCHAR(255) NOT NULL CHECK (length(btrim(name)) > 0),
    purchase_value NUMERIC(19, 0) NOT NULL CHECK (purchase_value >= 0),
    condition VARCHAR(16) NOT NULL CHECK (condition IN ('GOOD', 'DAMAGED', 'REPAIRING', 'RETIRED')),
    note VARCHAR(2000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_assets_host_created ON assets(host_id, created_at DESC, id ASC);

CREATE TABLE asset_condition_records (
    id UUID PRIMARY KEY,
    asset_id UUID NOT NULL REFERENCES assets(id),
    condition VARCHAR(16) NOT NULL CHECK (condition IN ('GOOD', 'DAMAGED', 'REPAIRING', 'RETIRED')),
    recorded_at TIMESTAMPTZ NOT NULL,
    actor_account_id UUID NOT NULL REFERENCES accounts(id),
    note VARCHAR(2000)
);
CREATE INDEX ix_asset_conditions_asset ON asset_condition_records(asset_id, recorded_at);

-- Room/AssetPlacement integration belongs to the later placement module (UC18).
-- UC17 never creates, moves or ends a placement, and never cascades history deletion.
