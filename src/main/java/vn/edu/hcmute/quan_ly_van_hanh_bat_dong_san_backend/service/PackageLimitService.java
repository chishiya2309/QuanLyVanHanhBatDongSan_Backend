package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;

public interface PackageLimitService {

    /**
     * Kiểm tra xem Host có được phép tạo thêm tòa nhà hay không (UC86).
     *
     * @param host Host đang thao tác
     * @param currentBuildingCount Tổng số tòa nhà hiện có của Host (gồm cả active=true và active=false)
     */
    void validateCanCreateBuilding(Host host, long currentBuildingCount);

    /**
     * Kiểm tra xem Host có được phép tạo thêm phòng hay không (UC86).
     *
     * @param host Host đang thao tác
     * @param currentRoomCount Tổng số phòng hiện có của Host
     */
    void validateCanCreateRoom(Host host, long currentRoomCount);
}
