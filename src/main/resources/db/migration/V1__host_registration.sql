CREATE TABLE IF NOT EXISTS accounts (
    id UUID PRIMARY KEY,
    login_name VARCHAR(255) NOT NULL,
    login_name_norm VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(255) NOT NULL,
    status VARCHAR(255) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_accounts_login_name_norm ON accounts(login_name_norm);

CREATE TABLE IF NOT EXISTS hosts (
    id UUID PRIMARY KEY,
    business_name VARCHAR(255) NOT NULL,
    office_address TEXT,
    business_phone VARCHAR(16) NOT NULL,
    business_email VARCHAR(254) NOT NULL,
    logo_url TEXT,
    account_id UUID NOT NULL UNIQUE REFERENCES accounts(id)
);

-- Legacy profiles must be backfilled from real data before these constraints.
-- PostgreSQL rolls back the migration if existing identities are incomplete.
ALTER TABLE hosts ALTER COLUMN business_phone SET NOT NULL;
ALTER TABLE hosts ALTER COLUMN business_email SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_hosts_business_email ON hosts(business_email);
CREATE UNIQUE INDEX IF NOT EXISTS uk_hosts_business_phone ON hosts(business_phone);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'hosts'::regclass AND conname = 'ck_hosts_email_normalized') THEN
        ALTER TABLE hosts ADD CONSTRAINT ck_hosts_email_normalized
            CHECK (business_email = lower(btrim(business_email)) AND length(business_email) > 0);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'hosts'::regclass AND conname = 'ck_hosts_phone_e164') THEN
        ALTER TABLE hosts ADD CONSTRAINT ck_hosts_phone_e164
            CHECK (business_phone ~ '^\+[1-9][0-9]{1,14}$');
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS customers (
    id UUID PRIMARY KEY,
    full_name VARCHAR(255) NOT NULL,
    phone VARCHAR(255),
    email VARCHAR(255),
    identity_type VARCHAR(255),
    identity_no VARCHAR(255),
    birth_date DATE,
    address TEXT,
    note TEXT,
    host_id UUID NOT NULL REFERENCES hosts(id),
    account_id UUID UNIQUE REFERENCES accounts(id),
    CONSTRAINT uk_customers_host_identity UNIQUE(host_id, identity_type, identity_no)
);
CREATE TABLE IF NOT EXISTS vehicles (
    id UUID PRIMARY KEY,
    type VARCHAR(255) NOT NULL,
    plate_number VARCHAR(255) NOT NULL,
    note TEXT,
    customer_id UUID NOT NULL REFERENCES customers(id)
);
CREATE INDEX IF NOT EXISTS ix_customers_host ON customers(host_id);
CREATE INDEX IF NOT EXISTS ix_vehicles_customer ON vehicles(customer_id);
