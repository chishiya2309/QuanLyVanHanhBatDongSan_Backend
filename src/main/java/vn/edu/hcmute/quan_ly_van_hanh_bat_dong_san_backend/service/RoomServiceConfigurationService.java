package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.RoomServiceRequests.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomServiceConfigurationResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomServiceConfigurationResponse.*;
import java.util.UUID;

public interface RoomServiceConfigurationService {
    RoomServiceConfigurationResponse get(UUID roomId);
    Available available(UUID roomId);
    Item add(UUID roomId, Add request);
    StatusResult setStatus(UUID roomId, UUID serviceId, Status request);
    Item setPrice(UUID roomId, UUID serviceId, Price request);
    record StatusResult(Item configuration, boolean changed) {}
}
