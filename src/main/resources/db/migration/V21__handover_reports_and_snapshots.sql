-- V21: Biên bản bàn giao nhận phòng (UC32 - FC-06-13) & trả phòng (UC33 - FC-06-16)

-- 1. Bổ sung các cột chi tiết cho bảng handover_reports (bảng đã được khởi tạo khung ở V16)
ALTER TABLE handover_reports ADD COLUMN IF NOT EXISTS room_condition TEXT;
ALTER TABLE handover_reports ADD COLUMN IF NOT EXISTS recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE handover_reports ADD COLUMN IF NOT EXISTS created_by UUID REFERENCES accounts(id);

-- Đảm bảo partial unique index cho MOVE_OUT (MOVE_IN đã có uk_confirmed_move_in từ V16)
CREATE UNIQUE INDEX IF NOT EXISTS uk_confirmed_move_out 
ON handover_reports (tenancy_id) 
WHERE confirmed = true AND type = 'MOVE_OUT';

-- Index hỗ trợ tìm kiếm biên bản theo lượt ở và thời điểm ghi nhận
CREATE INDEX IF NOT EXISTS idx_handover_reports_tenancy_recorded 
ON handover_reports (tenancy_id, recorded_at DESC);

-- 2. Bảng lưu hiện trạng tài sản tại thời điểm bàn giao (Handover Asset Condition Snapshot)
CREATE TABLE IF NOT EXISTS handover_asset_conditions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    handover_report_id UUID NOT NULL REFERENCES handover_reports(id) ON DELETE CASCADE,
    asset_id UUID NOT NULL REFERENCES assets(id),
    condition VARCHAR(30) NOT NULL,
    note TEXT,
    CONSTRAINT uk_handover_report_asset UNIQUE (handover_report_id, asset_id)
);

CREATE INDEX IF NOT EXISTS idx_handover_asset_conditions_report_id 
ON handover_asset_conditions (handover_report_id);

-- 3. Bảng lưu snapshot chỉ số công tơ dịch vụ đo đếm (Điện, Nước) tại thời điểm bàn giao
CREATE TABLE IF NOT EXISTS handover_meter_snapshots (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    handover_report_id UUID NOT NULL REFERENCES handover_reports(id) ON DELETE CASCADE,
    service_id UUID NOT NULL REFERENCES catalog_services(id),
    index_value NUMERIC(12, 2) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_handover_meter_index_positive CHECK (index_value >= 0),
    CONSTRAINT uk_handover_report_service UNIQUE (handover_report_id, service_id)
);

CREATE INDEX IF NOT EXISTS idx_handover_meter_snapshots_report_id 
ON handover_meter_snapshots (handover_report_id);

COMMENT ON TABLE handover_asset_conditions IS 'Lưu trữ hiện trạng từng tài sản trong phòng tại thời điểm lập biên bản bàn giao (UC32)';
COMMENT ON TABLE handover_meter_snapshots IS 'Lưu trữ snapshot chỉ số công tơ dịch vụ (Điện, Nước) tại thời điểm lập biên bản bàn giao (UC32)';
