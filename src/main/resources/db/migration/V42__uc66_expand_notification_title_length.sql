-- UC66: Expand notifications.title to VARCHAR(255) to match manual notification title limit.
ALTER TABLE notifications
    ALTER COLUMN title TYPE VARCHAR(255);
