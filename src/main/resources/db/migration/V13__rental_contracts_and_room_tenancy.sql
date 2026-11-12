-- 1. Bảng hợp đồng thuê (rental_contracts) kế thừa từ contracts(id)
CREATE TABLE IF NOT EXISTS rental_contracts (
    id UUID PRIMARY KEY REFERENCES contracts(id) ON DELETE CASCADE,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    deposit_required NUMERIC(15, 2) NOT NULL DEFAULT 0,
    cycle_months INTEGER NOT NULL DEFAULT 1,
    billing_anchor INTEGER NOT NULL DEFAULT 1,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    deposit_id UUID UNIQUE REFERENCES deposit_contracts(id) ON DELETE SET NULL,
    CONSTRAINT chk_rental_dates CHECK (end_date > start_date),
    CONSTRAINT chk_rental_cycle CHECK (cycle_months > 0),
    CONSTRAINT chk_rental_deposit CHECK (deposit_required >= 0),
    CONSTRAINT chk_billing_anchor CHECK (billing_anchor >= 1 AND billing_anchor <= 31)
);

CREATE INDEX IF NOT EXISTS idx_rental_contracts_status ON rental_contracts(status);
CREATE INDEX IF NOT EXISTS idx_rental_contracts_deposit_id ON rental_contracts(deposit_id);

COMMENT ON TABLE rental_contracts IS 'Hợp đồng thuê chính thức, kế thừa từ bảng contracts theo chiến lược JOINED';
COMMENT ON COLUMN rental_contracts.deposit_id IS 'Khóa ngoại liên kết hợp đồng đặt cọc nguồn nếu chuyển đổi từ cọc (UC26)';
COMMENT ON COLUMN rental_contracts.billing_anchor IS 'Mốc ngày trong tháng dùng để tính kỳ hóa đơn và chỉ số';

-- 2. Bảng lượt ở phòng (room_tenancies) theo dõi lịch sử thuê
CREATE TABLE IF NOT EXISTS room_tenancies (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rental_contract_id UUID NOT NULL REFERENCES rental_contracts(id) ON DELETE CASCADE,
    room_id UUID NOT NULL REFERENCES rooms(id) ON DELETE RESTRICT,
    from_date DATE NOT NULL,
    to_date DATE,
    rent NUMERIC(15, 2) NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_tenancy_dates CHECK (to_date IS NULL OR to_date >= from_date),
    CONSTRAINT chk_tenancy_rent CHECK (rent > 0)
);

CREATE INDEX IF NOT EXISTS idx_room_tenancies_contract ON room_tenancies(rental_contract_id);
CREATE INDEX IF NOT EXISTS idx_room_tenancies_room ON room_tenancies(room_id);
CREATE INDEX IF NOT EXISTS idx_room_tenancies_dates ON room_tenancies(from_date, to_date);

COMMENT ON TABLE room_tenancies IS 'Theo dõi lượt ở thực tế của phòng thuộc hợp đồng thuê (hỗ trợ chuyển phòng UC28)';
