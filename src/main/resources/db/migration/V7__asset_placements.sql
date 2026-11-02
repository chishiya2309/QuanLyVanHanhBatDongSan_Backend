CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE asset_placements (
    id UUID PRIMARY KEY,
    asset_id UUID NOT NULL REFERENCES assets(id),
    room_id UUID NOT NULL REFERENCES rooms(id),
    from_at TIMESTAMPTZ NOT NULL,
    to_at TIMESTAMPTZ,
    condition_at_start VARCHAR(16) NOT NULL
        CHECK (condition_at_start IN ('GOOD', 'DAMAGED', 'REPAIRING', 'RETIRED')),
    CONSTRAINT ck_asset_placements_time CHECK (to_at IS NULL OR to_at > from_at),
    CONSTRAINT uk_asset_placements_id_asset UNIQUE (id, asset_id),
    CONSTRAINT ex_asset_placements_no_overlap EXCLUDE USING gist (
        asset_id WITH =,
        tstzrange(from_at, to_at, '[)') WITH &&
    )
);
CREATE INDEX ix_asset_placements_history ON asset_placements(asset_id, from_at DESC, id ASC);
CREATE INDEX ix_asset_placements_room ON asset_placements(room_id);

-- Existing history intentionally keeps null context: current location cannot reconstruct old location.
ALTER TABLE asset_condition_records ADD COLUMN placement_id UUID;
ALTER TABLE asset_condition_records ADD CONSTRAINT fk_asset_condition_placement_asset
    FOREIGN KEY (placement_id, asset_id) REFERENCES asset_placements(id, asset_id);
CREATE INDEX ix_asset_conditions_placement ON asset_condition_records(placement_id, recorded_at);
