package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.BuildingMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateBuildingRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AreaResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BuildingResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BuildingOperationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Area;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Building;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PropertyActivityRecord;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AreaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BuildingRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.BuildingService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PackageLimitService;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class BuildingServiceImpl implements BuildingService {

    private final BuildingRepository buildingRepository;
    private final AreaRepository areaRepository;
    private final HostRepository hostRepository;
    private final AccountRepository accountRepository;
    private final PackageLimitService packageLimitService;

    @Override
    public List<AreaResponse> getActiveAreasForBuildingCreation() {
        UUID hostId = getCurrentHostId();
        log.info("Lấy danh sách các khu vực đang hoạt động cho hostId={}", hostId);
        try {
            List<Area> activeAreas = areaRepository.findAllByHostIdAndActiveTrueOrderByCreatedAtDesc(hostId);
            return activeAreas.stream().map(AreaResponse::from).toList();
        } catch (Exception e) {
            log.error("Lỗi khi tải danh sách khu vực hoạt động cho hostId={}: {}", hostId, e.getMessage(), e);
            throw new BuildingOperationException(BuildingMessages.LOAD_AREAS_FAILED, e);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BuildingResponse createBuilding(CreateBuildingRequest request) {
        SessionIdentity identity = getCurrentSessionIdentity();
        UUID hostId = identity.principal().hostId();
        UUID accountId = identity.principal().accountId();

        log.info("Bắt đầu tạo tòa nhà: name='{}', areaId={}, hostId={}", request.getName(), request.getAreaId(), hostId);

        // 1. Khóa bản ghi Host (PESSIMISTIC_WRITE) để đồng bộ hóa và chống Race Condition khi tạo đồng thời
        Host host = hostRepository.findByIdForUpdate(hostId)
                .orElseThrow(() -> new ResourceNotFoundException(BuildingMessages.AREA_NOT_FOUND_OR_FORBIDDEN));

        // 2. Xác minh khu vực tồn tại và thuộc quyền quản lý của Host
        Area area = areaRepository.findByIdAndHostId(request.getAreaId(), hostId)
                .orElseThrow(() -> new ResourceNotFoundException(BuildingMessages.AREA_NOT_FOUND_OR_FORBIDDEN));

        // Kiểm tra khu vực còn hoạt động hay không
        if (Boolean.FALSE.equals(area.getActive())) {
            log.warn("Từ chối tạo tòa nhà vì khu vực {} (hostId={}) đã ngừng hoạt động", area.getId(), hostId);
            throw new ConflictException(BuildingMessages.AREA_INACTIVE);
        }

        // 3. Thực hiện UC86 - Kiểm tra giới hạn gói
        long currentBuildingCount = buildingRepository.countByArea_Host_Id(hostId);
        packageLimitService.validateCanCreateBuilding(host, currentBuildingCount);

        // 4. Tạo mới Building và PropertyActivityRecord đầu tiên
        String normalizedName = request.getName().trim();
        String normalizedAddress = request.getAddress().trim();

        Building building = Building.builder()
                .area(area)
                .name(normalizedName)
                .address(normalizedAddress)
                .active(true)
                .build();

        Account actor = accountId != null ? accountRepository.findById(accountId).orElse(null) : null;

        PropertyActivityRecord initialRecord = PropertyActivityRecord.builder()
                .active(true)
                .changedAt(Instant.now())
                .actorAccount(actor)
                .build();

        building.addActivityRecord(initialRecord);

        try {
            Building savedBuilding = buildingRepository.save(building);
            log.info("Tạo tòa nhà thành công: id={}, name='{}', areaId={}", savedBuilding.getId(), savedBuilding.getName(), area.getId());
            return BuildingResponse.from(savedBuilding);
        } catch (Exception e) {
            log.error("Lỗi khi lưu tòa nhà cho hostId={}: {}", hostId, e.getMessage(), e);
            throw new BuildingOperationException(BuildingMessages.CREATE_FAILED, e);
        }
    }

    private SessionIdentity getCurrentSessionIdentity() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof SessionIdentity identity)) {
            throw new AuthFailure(HttpStatus.UNAUTHORIZED, BuildingMessages.SESSION_INVALID);
        }
        if (identity.principal() == null || identity.principal().hostId() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, BuildingMessages.FORBIDDEN);
        }
        return identity;
    }

    private UUID getCurrentHostId() {
        return getCurrentSessionIdentity().principal().hostId();
    }
}

