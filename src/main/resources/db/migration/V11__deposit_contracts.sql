CREATE TABLE IF NOT EXISTS contracts (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES hosts(id),
    customer_id UUID NOT NULL REFERENCES customers(id),
    contract_number VARCHAR(50) NOT NULL,
    contract_type VARCHAR(30) NOT NULL,
    party_snapshot JSONB,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_contracts_host_number UNIQUE (host_id, contract_number)
);

CREATE TABLE IF NOT EXISTS deposit_contracts (
    id UUID PRIMARY KEY REFERENCES contracts(id) ON DELETE CASCADE,
    room_id UUID NOT NULL REFERENCES rooms(id),
    amount_required NUMERIC(18,2) NOT NULL,
    reserved_from DATE NOT NULL,
    move_in_date DATE NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'RESERVED',
    note TEXT
);

CREATE INDEX IF NOT EXISTS idx_contracts_host_customer ON contracts(host_id, customer_id);
CREATE INDEX IF NOT EXISTS idx_deposit_contracts_room_status ON deposit_contracts(room_id, status);

