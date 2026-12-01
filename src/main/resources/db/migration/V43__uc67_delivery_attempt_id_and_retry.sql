-- UC67: Add surrogate id and manual_retry_count to notification_delivery_attempts for in-place manual retry.
ALTER TABLE notification_delivery_attempts
    ADD COLUMN id UUID NOT NULL DEFAULT gen_random_uuid(),
    ADD COLUMN manual_retry_count INTEGER NOT NULL DEFAULT 0;

CREATE UNIQUE INDEX uq_notification_delivery_attempts_id
    ON notification_delivery_attempts(id);

CREATE INDEX ix_notification_delivery_attempts_channel_status
    ON notification_delivery_attempts(channel, status, scheduled_at);
