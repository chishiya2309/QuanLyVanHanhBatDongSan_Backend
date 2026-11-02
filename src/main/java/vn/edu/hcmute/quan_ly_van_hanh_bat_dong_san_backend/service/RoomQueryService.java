package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.RoomFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BuildingOverviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomDetailOverviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomHistoryResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomSearchItemResponse;

import java.util.List;
import java.util.UUID;

public interface RoomQueryService {

    List<RoomSearchItemResponse> searchRooms(RoomFilterRequest filter);

    BuildingOverviewResponse getBuildingOverview(UUID buildingId);

    RoomDetailOverviewResponse getRoomDetail(UUID roomId);

    RoomHistoryResponse getRoomHistory(UUID roomId);
}

