-- Bổ sung thông tin hủy cọc cho bảng deposit_contracts
ALTER TABLE deposit_contracts
ADD COLUMN IF NOT EXISTS cancelled_at TIMESTAMPTZ,
ADD COLUMN IF NOT EXISTS cancel_reason TEXT;

COMMENT ON COLUMN deposit_contracts.cancelled_at IS 'Thời điểm Host thực hiện hủy hợp đồng đặt cọc';
COMMENT ON COLUMN deposit_contracts.cancel_reason IS 'Lý do hủy hợp đồng đặt cọc';

