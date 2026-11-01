package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateRoomRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateRoomRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomDetailResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomResponse;

import java.util.List;
import java.util.UUID;

public interface RoomService {

    List<RoomResponse> getRoomsByBuilding(UUID buildingId);

    RoomResponse createRoom(UUID buildingId, CreateRoomRequest request);

    RoomDetailResponse getRoomDetail(UUID buildingId, UUID roomId);

    RoomDetailResponse getRoomDetail(UUID roomId);

    RoomResponse updateRoom(UUID buildingId, UUID roomId, UpdateRoomRequest request);

    RoomResponse updateRoom(UUID roomId, UpdateRoomRequest request);
}
