package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.BuildingMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BuildingOperationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PackageLimitService;

@Service
@Slf4j
public class PackageLimitServiceImpl implements PackageLimitService {

    @Value("${app.plan.default-max-buildings:10}")
    private int defaultMaxBuildings;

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
}

