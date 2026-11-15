-- Bổ sung thông tin chỉ số điện nước bàn giao (start/end) và ghi chú khi chuyển phòng (UC30)
ALTER TABLE room_tenancies
    ADD COLUMN IF NOT EXISTS start_electricity_index NUMERIC(10, 2),
    ADD COLUMN IF NOT EXISTS start_water_index NUMERIC(10, 2),
    ADD COLUMN IF NOT EXISTS end_electricity_index NUMERIC(10, 2),
    ADD COLUMN IF NOT EXISTS end_water_index NUMERIC(10, 2),
    ADD COLUMN IF NOT EXISTS handover_note TEXT;

COMMENT ON COLUMN room_tenancies.start_electricity_index IS 'Chỉ số điện chốt bàn giao tại thời điểm bắt đầu lượt ở';
COMMENT ON COLUMN room_tenancies.start_water_index IS 'Chỉ số nước chốt bàn giao tại thời điểm bắt đầu lượt ở';
COMMENT ON COLUMN room_tenancies.end_electricity_index IS 'Chỉ số điện chốt bàn giao tại thời điểm kết thúc lượt ở / chuyển phòng';
COMMENT ON COLUMN room_tenancies.end_water_index IS 'Chỉ số nước chốt bàn giao tại thời điểm kết thúc lượt ở / chuyển phòng';
COMMENT ON COLUMN room_tenancies.handover_note IS 'Ghi chú bàn giao hoặc lý do chuyển phòng';
