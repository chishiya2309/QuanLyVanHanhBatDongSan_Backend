ALTER TABLE hosts ADD COLUMN expiry_threshold_days integer;
ALTER TABLE hosts ADD CONSTRAINT ck_host_expiry_threshold_days
    CHECK (expiry_threshold_days BETWEEN 1 AND 365);
