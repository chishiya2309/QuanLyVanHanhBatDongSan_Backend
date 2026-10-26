CREATE TABLE admin_profiles (
    id UUID PRIMARY KEY,
    full_name VARCHAR(255) NOT NULL,
    email VARCHAR(254) NOT NULL,
    phone_number VARCHAR(16),
    account_id UUID NOT NULL UNIQUE REFERENCES accounts(id),
    CONSTRAINT ck_admin_profiles_name CHECK (length(btrim(full_name)) > 0),
    CONSTRAINT ck_admin_profiles_phone CHECK (phone_number IS NULL OR phone_number ~ '^\+[1-9][0-9]{1,14}$')
);
ALTER TABLE hosts ADD COLUMN logo_object_key TEXT;
