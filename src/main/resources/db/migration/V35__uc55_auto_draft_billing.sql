ALTER TABLE hosts
    ADD COLUMN auto_draft_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN auto_draft_updated_at TIMESTAMPTZ;

CREATE TABLE scheduler_locks (
    lock_name VARCHAR(100) PRIMARY KEY,
    locked_until TIMESTAMPTZ NOT NULL,
    locked_by VARCHAR(120) NOT NULL,
    acquired_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE auto_draft_job_runs (
    id UUID PRIMARY KEY,
    run_date DATE NOT NULL,
    started_at TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    status VARCHAR(30) NOT NULL CHECK (status IN ('RUNNING', 'COMPLETED', 'SKIPPED_LOCKED', 'FAILED')),
    total_hosts_scanned INTEGER NOT NULL DEFAULT 0,
    total_contracts_scanned INTEGER NOT NULL DEFAULT 0,
    created_count INTEGER NOT NULL DEFAULT 0,
    waiting_meter_count INTEGER NOT NULL DEFAULT 0,
    error_count INTEGER NOT NULL DEFAULT 0,
    expired_count INTEGER NOT NULL DEFAULT 0,
    details JSONB NOT NULL DEFAULT '{}'::jsonb
);

CREATE INDEX ix_auto_draft_job_runs_date ON auto_draft_job_runs(run_date DESC, started_at DESC);

CREATE TABLE host_notifications (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES hosts(id),
    type VARCHAR(50) NOT NULL,
    title VARCHAR(200) NOT NULL,
    body TEXT NOT NULL,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    summary_hash VARCHAR(64),
    run_date DATE NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_host_notifications_inbox ON host_notifications(host_id, created_at DESC, id DESC);
CREATE UNIQUE INDEX uk_host_notifications_daily_summary
    ON host_notifications(host_id, type, run_date, summary_hash)
    WHERE summary_hash IS NOT NULL;
