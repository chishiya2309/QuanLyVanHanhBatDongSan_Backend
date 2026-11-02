package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ChangeBuildingAreaRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateBuildingRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateBuildingRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AreaResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BuildingResponse;

import java.util.List;
import java.util.UUID;

public interface BuildingService {

    /**
     * Lấy danh sách các khu vực đang hoạt động thuộc quyền quản lý của Host hiện
     * tại (Bước 5 - UC11).
     */
    List<AreaResponse> getActiveAreasForBuildingCreation();

    /**
     * Tạo tòa nhà mới kèm bản ghi lịch sử trạng thái ban đầu trong cùng Transaction
     * (UC11).
     */
    BuildingResponse createBuilding(CreateBuildingRequest request);

    /**
     * Lấy danh sách toàn bộ tòa nhà thuộc Host hiện tại (UC12).
     */
    List<BuildingResponse> getBuildingsByCurrentHost();

    /**
     * Lấy chi tiết tòa nhà thuộc quyền quản lý của Host (UC12).
     */
    BuildingResponse getBuildingDetail(UUID buildingId);

    /**
     * Cập nhật tên và địa chỉ tòa nhà (UC12 - Luồng chính).
     */
    BuildingResponse updateBuildingInfo(UUID buildingId, UpdateBuildingRequest request);

    /**
     * Thay đổi khu vực trực thuộc của tòa nhà (UC12 - Luồng thay thế A).
     */
    BuildingResponse changeBuildingArea(UUID buildingId, ChangeBuildingAreaRequest request);

    /**
     * Ngừng hoạt động tòa nhà và ghi nhận lịch sử (UC12 - Luồng thay thế B).
     */
    BuildingResponse deactivateBuilding(UUID buildingId);

    /**
     * Kích hoạt lại tòa nhà và ghi nhận lịch sử (UC12 - Luồng thay thế C).
     */
    BuildingResponse reactivateBuilding(UUID buildingId);
}
