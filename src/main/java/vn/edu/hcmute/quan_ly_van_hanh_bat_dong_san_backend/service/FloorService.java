package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateFloorRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateFloorRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FloorResponse;

import java.util.List;
import java.util.UUID;

public interface FloorService {

    void deleteFloor(UUID buildingId, UUID floorId);

    List<FloorResponse> getFloorsByBuilding(UUID buildingId);

    FloorResponse createFloor(UUID buildingId, CreateFloorRequest request);

    FloorResponse updateFloor(UUID buildingId, UUID floorId, UpdateFloorRequest request);
}

