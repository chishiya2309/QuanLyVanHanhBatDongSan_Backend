-- UC31: Biên bản thanh lý và quyết toán tài chính hợp đồng thuê
CREATE TABLE termination_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rental_contract_id UUID NOT NULL UNIQUE REFERENCES rental_contracts(id) ON DELETE CASCADE,
    ended_at DATE NOT NULL,
    deposit_held NUMERIC(15, 2) NOT NULL DEFAULT 0,
    debt_remaining NUMERIC(15, 2) NOT NULL DEFAULT 0,
    deduction_amount NUMERIC(15, 2) NOT NULL DEFAULT 0,
    refund_due NUMERIC(15, 2) NOT NULL DEFAULT 0,
    reason TEXT NOT NULL,
    deduction_reason TEXT,
    status VARCHAR(30) NOT NULL DEFAULT 'CONFIRMED',
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by UUID REFERENCES accounts(id)
);

CREATE INDEX idx_termination_records_rental_contract_id ON termination_records(rental_contract_id);
CREATE INDEX idx_termination_records_status ON termination_records(status);

COMMENT ON TABLE termination_records IS 'Biên bản thanh lý và quyết toán tài chính khi chấm dứt hợp đồng thuê (UC31)';
COMMENT ON COLUMN termination_records.rental_contract_id IS 'Hợp đồng thuê được thanh lý';
COMMENT ON COLUMN termination_records.ended_at IS 'Ngày kết thúc thực tế của hợp đồng';
COMMENT ON COLUMN termination_records.deposit_held IS 'Tiền cọc giữ chỗ/thuê nhà đang giữ tại thời điểm thanh lý';
COMMENT ON COLUMN termination_records.debt_remaining IS 'Tổng công nợ tiền phòng và dịch vụ chưa thanh toán';
COMMENT ON COLUMN termination_records.deduction_amount IS 'Khoản khấu trừ bồi thường tài sản hư hại hoặc chi phí dọn dẹp';
COMMENT ON COLUMN termination_records.refund_due IS 'Số tiền thực tế: > 0 hoàn cọc cho khách, < 0 khách nộp bù, = 0 cân bằng';
COMMENT ON COLUMN termination_records.reason IS 'Lý do chấm dứt / thanh lý hợp đồng thuê';
COMMENT ON COLUMN termination_records.deduction_reason IS 'Giải trình chi tiết các khoản khấu trừ / bồi thường';
COMMENT ON COLUMN termination_records.status IS 'Trạng thái quyết toán: CONFIRMED, SETTLED, CANCELLED';
