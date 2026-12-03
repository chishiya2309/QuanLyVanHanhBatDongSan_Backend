-- UC90: Host invoice due days and prorate mode settings
ALTER TABLE host_notification_settings
    ADD COLUMN IF NOT EXISTS invoice_due_days INTEGER NOT NULL DEFAULT 5,
    ADD COLUMN IF NOT EXISTS prorate_mode VARCHAR(30) NOT NULL DEFAULT 'ACTUAL_MONTH_DAYS';

ALTER TABLE host_notification_settings
    DROP CONSTRAINT IF EXISTS chk_host_notification_settings_invoice_due_days;
ALTER TABLE host_notification_settings
    ADD CONSTRAINT chk_host_notification_settings_invoice_due_days CHECK (invoice_due_days >= 1);

ALTER TABLE host_notification_settings
    DROP CONSTRAINT IF EXISTS chk_host_notification_settings_prorate_mode;
ALTER TABLE host_notification_settings
    ADD CONSTRAINT chk_host_notification_settings_prorate_mode CHECK (prorate_mode IN ('ACTUAL_MONTH_DAYS', 'THIRTY_DAY_MONTH'));
