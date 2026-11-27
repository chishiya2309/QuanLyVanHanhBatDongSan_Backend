-- UC56: Cash entry attachments and query/aggregation performance indexes.

CREATE TABLE cash_entry_attachments (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES hosts(id),
    entry_id UUID NOT NULL REFERENCES cash_entries(id),
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size BIGINT NOT NULL CHECK (file_size > 0),
    storage_key VARCHAR(500) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_cash_entry_attachments_entry
    ON cash_entry_attachments(host_id, entry_id, created_at);

CREATE INDEX ix_cash_entries_host_occurred_desc
    ON cash_entries(host_id, occurred_at DESC, id DESC);

CREATE INDEX ix_cash_entries_host_filters
    ON cash_entries(host_id, occurred_at DESC, direction, origin, affects_profit);
