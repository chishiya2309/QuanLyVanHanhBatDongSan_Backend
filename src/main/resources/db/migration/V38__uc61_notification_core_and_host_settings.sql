-- UC61-UC68: Extend Notification Module tables (from V25) for multi-type, multi-channel notifications
-- and add host_notification_settings (FC-15-09, FC-15-10, FC-15-11, FC-15-12).

ALTER TABLE notifications
    ALTER COLUMN payment_id DROP NOT NULL,
    ADD COLUMN host_id UUID REFERENCES hosts(id),
    ADD COLUMN invoice_id UUID REFERENCES invoices(id),
    ADD COLUMN event_key VARCHAR(255),
    ADD COLUMN action_url VARCHAR(500);

CREATE UNIQUE INDEX uq_notifications_event_key
    ON notifications(event_key)
    WHERE event_key IS NOT NULL;

CREATE INDEX ix_notifications_host_created
    ON notifications(host_id, created_at DESC);

CREATE INDEX ix_notifications_host_type
    ON notifications(host_id, type);

ALTER TABLE notification_receipts
    ADD COLUMN account_id UUID REFERENCES accounts(id),
    ADD COLUMN read_at TIMESTAMPTZ;

CREATE INDEX ix_notification_receipts_account_unread
    ON notification_receipts(account_id, read_at)
    WHERE account_id IS NOT NULL;

ALTER TABLE notification_delivery_attempts
    DROP CONSTRAINT IF EXISTS notification_delivery_attempts_channel_check;

ALTER TABLE notification_delivery_attempts
    ADD CONSTRAINT notification_delivery_attempts_channel_check
        CHECK (channel IN ('IN_APP', 'EMAIL')),
    ADD COLUMN recipient_address VARCHAR(255),
    ADD COLUMN error_reason TEXT,
    ADD COLUMN delivered_at TIMESTAMPTZ;

CREATE TABLE host_notification_settings (
    host_id UUID PRIMARY KEY REFERENCES hosts(id),
    email_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    new_invoice_notification_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    payment_reminder_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    payment_reminder_days INTEGER NOT NULL DEFAULT 3 CHECK (payment_reminder_days >= 0),
    overdue_alert_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    contract_reminder_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    contract_reminder_days VARCHAR(100) NOT NULL DEFAULT '30,15,7',
    billing_reminder_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
