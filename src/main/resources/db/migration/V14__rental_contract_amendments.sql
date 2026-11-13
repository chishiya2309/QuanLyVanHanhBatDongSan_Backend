-- Tạo bảng quản lý phụ lục gia hạn hợp đồng thuê (Amendment theo OOP v3)
CREATE TABLE contract_amendments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rental_contract_id UUID NOT NULL REFERENCES rental_contracts(id) ON DELETE CASCADE,
    old_end_date DATE NOT NULL,
    new_end_date DATE NOT NULL,
    reason TEXT NOT NULL,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by UUID REFERENCES accounts(id),
    CONSTRAINT chk_amendment_dates CHECK (new_end_date > old_end_date)
);

CREATE INDEX idx_amendments_rental_contract ON contract_amendments(rental_contract_id);
CREATE INDEX idx_amendments_recorded_at ON contract_amendments(recorded_at);
CREATE INDEX idx_amendments_created_by ON contract_amendments(created_by);

COMMENT ON TABLE contract_amendments IS 'Lịch sử các phụ lục gia hạn hợp đồng thuê';
COMMENT ON COLUMN contract_amendments.old_end_date IS 'Ngày kết thúc trước khi gia hạn';
COMMENT ON COLUMN contract_amendments.new_end_date IS 'Ngày kết thúc mới sau khi gia hạn';
COMMENT ON COLUMN contract_amendments.reason IS 'Lý do thực hiện gia hạn hợp đồng';
