package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.BuildingMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BuildingOperationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PropertyOperationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PackageLimitService;

@Service
@Slf4j
public class PackageLimitServiceImpl implements PackageLimitService {

    @Value("${app.plan.default-max-buildings:10}")
    private int defaultMaxBuildings;

    @Value("${app.plan.default-max-rooms:50}")
    private int defaultMaxRooms;

    @Override
    public void validateCanCreateBuilding(Host host, long currentBuildingCount) {
        log.info("Kiểm tra giới hạn gói cho hostId={}: currentCount={}, maxBuildings={}",
                host.getId(), currentBuildingCount, defaultMaxBuildings);
        try {
            if (currentBuildingCount >= defaultMaxBuildings) {
                log.warn("Host {} đã đạt giới hạn tối đa số tòa nhà: {}/{}", host.getId(), currentBuildingCount, defaultMaxBuildings);
                throw new ConflictException(BuildingMessages.PACKAGE_LIMIT_EXCEEDED);
            }
        } catch (ConflictException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi khi kiểm tra giới hạn gói cho hostId={}: {}", host.getId(), e.getMessage(), e);
            throw new BuildingOperationException(BuildingMessages.PACKAGE_CHECK_FAILED, e);
        }
    }

    @Override
    public void validateCanCreateRoom(Host host, long currentRoomCount) {
        log.info("Kiểm tra giới hạn gói tạo phòng cho hostId={}: currentCount={}, maxRooms={}",
                host.getId(), currentRoomCount, defaultMaxRooms);
        try {
            if (currentRoomCount >= defaultMaxRooms) {
                log.warn("Host {} đã đạt giới hạn tối đa số phòng: {}/{}", host.getId(), currentRoomCount, defaultMaxRooms);
                throw new ConflictException(PropertyMessages.ROOM_PACKAGE_LIMIT_EXCEEDED);
            }
        } catch (ConflictException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi khi kiểm tra giới hạn gói tạo phòng cho hostId={}: {}", host.getId(), e.getMessage(), e);
            throw new PropertyOperationException(PropertyMessages.ROOM_PACKAGE_CHECK_FAILED, e);
        }
    }
}
