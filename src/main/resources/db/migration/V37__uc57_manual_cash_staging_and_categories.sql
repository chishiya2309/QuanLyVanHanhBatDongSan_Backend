-- UC57: Staging table for manual cash entry attachments and active flag / standard categories.

ALTER TABLE cash_categories
    ADD COLUMN IF NOT EXISTS active BOOLEAN NOT NULL DEFAULT TRUE;

INSERT INTO cash_categories (code, name, direction, default_affects_profit, active) VALUES
    ('VIOLATION_FEE', 'Thu phạt vi phạm', 'IN', true, true),
    ('ASSET_LIQUIDATION', 'Thu thanh lý tài sản cũ', 'IN', true, true)
ON CONFLICT (code) DO NOTHING;

CREATE TABLE cash_attachment_staging (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES hosts(id),
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size BIGINT NOT NULL CHECK (file_size > 0),
    storage_key VARCHAR(500) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_cash_attachment_staging_host_created
    ON cash_attachment_staging(host_id, created_at);
