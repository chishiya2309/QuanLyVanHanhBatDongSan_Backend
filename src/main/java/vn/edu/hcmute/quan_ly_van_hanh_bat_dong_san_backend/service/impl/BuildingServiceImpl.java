package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.BuildingMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ChangeBuildingAreaRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateBuildingRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateBuildingRequest;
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

        log.info("Bắt đầu tạo tòa nhà: name='{}', areaId={}, hostId={}", request.getName(), request.getAreaId(),
                hostId);

        // 1. Khóa bản ghi Host (PESSIMISTIC_WRITE) để đồng bộ hóa và chống Race
        // Condition khi tạo đồng thời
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
            log.info("Tạo tòa nhà thành công: id={}, name='{}', areaId={}", savedBuilding.getId(),
                    savedBuilding.getName(), area.getId());
            return BuildingResponse.from(savedBuilding);
        } catch (Exception e) {
            log.error("Lỗi khi lưu tòa nhà cho hostId={}: {}", hostId, e.getMessage(), e);
            throw new BuildingOperationException(BuildingMessages.CREATE_FAILED, e);
        }
    }

    @Override
    public List<BuildingResponse> getBuildingsByCurrentHost() {
        UUID hostId = getCurrentHostId();
        log.info("Lấy danh sách tòa nhà cho hostId={}", hostId);
        List<Building> buildings = buildingRepository.findAllByArea_Host_IdOrderByCreatedAtDesc(hostId);
        return buildings.stream().map(BuildingResponse::from).toList();
    }

    @Override
    public BuildingResponse getBuildingDetail(UUID buildingId) {
        UUID hostId = getCurrentHostId();
        log.info("Lấy chi tiết tòa nhà buildingId={} cho hostId={}", buildingId, hostId);
        Building building = buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(BuildingMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN));
        return BuildingResponse.from(building);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BuildingResponse updateBuildingInfo(UUID buildingId, UpdateBuildingRequest request) {
        UUID hostId = getCurrentHostId();
        log.info("Cập nhật thông tin tòa nhà buildingId={} cho hostId={}", buildingId, hostId);

        Building building = buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(BuildingMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN));

        building.update(request.getName().trim(), request.getAddress().trim());

        try {
            Building updated = buildingRepository.save(building);
            log.info("Cập nhật tòa nhà thành công: id={}, name='{}'", updated.getId(), updated.getName());
            return BuildingResponse.from(updated);
        } catch (Exception e) {
            log.error("Lỗi khi cập nhật tòa nhà buildingId={}: {}", buildingId, e.getMessage(), e);
            throw new BuildingOperationException(BuildingMessages.OPERATION_FAILED, e);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BuildingResponse changeBuildingArea(UUID buildingId, ChangeBuildingAreaRequest request) {
        UUID hostId = getCurrentHostId();
        log.info("Thay đổi khu vực cho tòa nhà buildingId={} sang targetAreaId={}, hostId={}",
                buildingId, request.getTargetAreaId(), hostId);

        Building building = buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(BuildingMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN));

        Area targetArea = areaRepository.findByIdAndHostId(request.getTargetAreaId(), hostId)
                .orElseThrow(() -> new ResourceNotFoundException(BuildingMessages.TARGET_AREA_UNAVAILABLE));

        if (Boolean.FALSE.equals(targetArea.getActive())) {
            log.warn("Khu vực đích {} đã ngừng hoạt động", targetArea.getId());
            throw new ConflictException(BuildingMessages.AREA_INACTIVE);
        }

        if (building.getArea() != null && building.getArea().getId().equals(request.getTargetAreaId())) {
            log.warn("Tòa nhà {} đang thuộc đúng khu vực đích {}", buildingId, request.getTargetAreaId());
            throw new ConflictException(BuildingMessages.SAME_AREA);
        }

        building.changeArea(targetArea);

        try {
            Building updated = buildingRepository.save(building);
            log.info("Thay đổi khu vực tòa nhà thành công: id={}, newAreaId={}", updated.getId(), targetArea.getId());
            return BuildingResponse.from(updated);
        } catch (Exception e) {
            log.error("Lỗi khi thay đổi khu vực tòa nhà buildingId={}: {}", buildingId, e.getMessage(), e);
            throw new BuildingOperationException(BuildingMessages.OPERATION_FAILED, e);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BuildingResponse deactivateBuilding(UUID buildingId) {
        SessionIdentity identity = getCurrentSessionIdentity();
        UUID hostId = identity.principal().hostId();
        UUID accountId = identity.principal().accountId();

        hostRepository.findByIdForUpdate(hostId)
                .orElseThrow(() -> new ResourceNotFoundException(BuildingMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN));

        log.info("Ngừng hoạt động tòa nhà buildingId={} cho hostId={}", buildingId, hostId);

        Building building = buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(BuildingMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN));

        if (Boolean.FALSE.equals(building.getActive())) {
            log.warn("Tòa nhà {} vốn đã ngừng hoạt động", buildingId);
            throw new ConflictException(BuildingMessages.ALREADY_DEACTIVATED);
        }

        building.deactivate();

        Account actor = accountId != null ? accountRepository.findById(accountId).orElse(null) : null;
        PropertyActivityRecord record = PropertyActivityRecord.builder()
                .active(false)
                .changedAt(Instant.now())
                .actorAccount(actor)
                .build();

        building.addActivityRecord(record);

        try {
            Building updated = buildingRepository.save(building);
            log.info("Ngừng hoạt động tòa nhà thành công: id={}", updated.getId());
            return BuildingResponse.from(updated);
        } catch (Exception e) {
            log.error("Lỗi khi ngừng hoạt động tòa nhà buildingId={}: {}", buildingId, e.getMessage(), e);
            throw new BuildingOperationException(BuildingMessages.OPERATION_FAILED, e);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BuildingResponse reactivateBuilding(UUID buildingId) {
        SessionIdentity identity = getCurrentSessionIdentity();
        UUID hostId = identity.principal().hostId();
        UUID accountId = identity.principal().accountId();

        log.info("Kích hoạt lại tòa nhà buildingId={} cho hostId={}", buildingId, hostId);

        Building building = buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(BuildingMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN));

        if (Boolean.TRUE.equals(building.getActive())) {
            log.warn("Tòa nhà {} vốn đang hoạt động", buildingId);
            throw new ConflictException(BuildingMessages.ALREADY_ACTIVE);
        }

        building.activate();

        Account actor = accountId != null ? accountRepository.findById(accountId).orElse(null) : null;
        PropertyActivityRecord record = PropertyActivityRecord.builder()
                .active(true)
                .changedAt(Instant.now())
                .actorAccount(actor)
                .build();

        building.addActivityRecord(record);

        try {
            Building updated = buildingRepository.save(building);
            log.info("Kích hoạt lại tòa nhà thành công: id={}", updated.getId());
            return BuildingResponse.from(updated);
        } catch (Exception e) {
            log.error("Lỗi khi kích hoạt lại tòa nhà buildingId={}: {}", buildingId, e.getMessage(), e);
            throw new BuildingOperationException(BuildingMessages.OPERATION_FAILED, e);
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
