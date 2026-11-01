package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateBuildingRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AreaResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BuildingResponse;

import java.util.List;

public interface BuildingService {

    /**
     * Lấy danh sách các khu vực đang hoạt động thuộc quyền quản lý của Host hiện tại (Bước 5).
     */
    List<AreaResponse> getActiveAreasForBuildingCreation();

    /**
     * Tạo tòa nhà mới kèm bản ghi lịch sử trạng thái ban đầu trong cùng Transaction (Bước 6 -> 14).
     */
    BuildingResponse createBuilding(CreateBuildingRequest request);
}

