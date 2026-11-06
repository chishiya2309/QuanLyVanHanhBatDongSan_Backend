package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Room;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.RoomServiceDefaults;
import java.util.UUID;

public interface RoomServiceApplicationService {
    RoomServiceDefaults prepare(UUID buildingId);
    void apply(Room room, RoomServiceDefaults defaults);
}
