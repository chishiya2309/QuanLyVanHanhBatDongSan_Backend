package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateFloorRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateFloorRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FloorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PropertyOperationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Building;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Floor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BuildingRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FloorRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.FloorService;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.DuplicateResourceException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class FloorServiceImpl implements FloorService {

    private final FloorRepository floorRepository;
    private final BuildingRepository buildingRepository;
    private final HostRepository hostRepository;

    private void lockHost(UUID hostId) {
        hostRepository.findByIdForUpdate(hostId)
                .orElseThrow(() -> new ResourceNotFoundException(PropertyMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFloor(UUID buildingId, UUID floorId) {
        UUID hostId = getCurrentHostId();
        try {
            lockHost(hostId);
            verifyActiveBuildingOwnership(buildingId, hostId);
            if (floorRepository.deleteIfEmpty(floorId, buildingId) == 0) {
                floorRepository.findByIdAndBuildingId(floorId, buildingId)
                        .orElseThrow(() -> new ResourceNotFoundException(PropertyMessages.FLOOR_INVALID, "floorId"));
                long count = floorRepository.countRooms(floorId);
                throw new ConflictException("Không thể xóa tầng vì tầng này có " + count + " phòng.");
            }
            log.info("Đã xóa tầng hostId={} buildingId={} floorId={}", hostId, buildingId, floorId);
        } catch (RuntimeException failure) {
            log.warn("Không xóa được tầng hostId={} buildingId={} floorId={} reason={}",
                    hostId, buildingId, floorId, failure.getClass().getSimpleName());
            throw failure;
        }
    }

    @Override
    public List<FloorResponse> getFloorsByBuilding(UUID buildingId) {
        UUID hostId = getCurrentHostId();
        log.info("Lấy danh sách tầng cho buildingId={}, hostId={}", buildingId, hostId);

        // Kiểm tra quyền sở hữu tòa nhà (Ngoại lệ 4d)
        verifyBuildingOwnership(buildingId, hostId);

        try {
            List<Floor> floors = floorRepository.findAllByBuildingIdOrderByLevelAsc(buildingId);
            return floors.stream().map(FloorResponse::from).toList();
        } catch (Exception e) {
            log.error("Lỗi khi tải danh sách tầng cho buildingId={}: {}", buildingId, e.getMessage(), e);
            throw new PropertyOperationException(PropertyMessages.LOAD_FLOORS_FAILED, e);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FloorResponse createFloor(UUID buildingId, CreateFloorRequest request) {
        UUID hostId = getCurrentHostId();
        lockHost(hostId);
        log.info("Thêm tầng mới vào buildingId={}, hostId={}, level={}, name='{}'",
                buildingId, hostId, request.getLevel(), request.getName());

        // 1. Kiểm tra tòa nhà tồn tại, thuộc quyền quản lý của Host và còn khả dụng (Ngoại lệ 4d)
        Building building = verifyActiveBuildingOwnership(buildingId, hostId);

        // 2. Kiểm tra trùng cấp tầng trong tòa nhà (Ngoại lệ 11a.c)
        if (floorRepository.existsByBuildingIdAndLevel(buildingId, request.getLevel())) {
            log.warn("Cấp tầng {} đã tồn tại trong buildingId={}", request.getLevel(), buildingId);
            throw new DuplicateResourceException(Map.of("level", PropertyMessages.FLOOR_LEVEL_DUPLICATE));
        }

        // 3. Tạo entity Floor và lưu độc lập
        Floor floor = Floor.builder()
                .building(building)
                .name(request.getName().trim())
                .level(request.getLevel())
                .build();

        try {
            Floor saved = floorRepository.save(floor);
            log.info("Thêm tầng thành công: floorId={}, buildingId={}, level={}",
                    saved.getId(), buildingId, saved.getLevel());
            return FloorResponse.from(saved);
        } catch (ConflictException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi khi lưu tầng mới: buildingId={}, level={}: {}", buildingId, request.getLevel(), e.getMessage(), e);
            throw new PropertyOperationException(PropertyMessages.FLOOR_CREATE_FAILED, e);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FloorResponse updateFloor(UUID buildingId, UUID floorId, UpdateFloorRequest request) {
        UUID hostId = getCurrentHostId();
        lockHost(hostId);
        log.info("Cập nhật tầng floorId={} cho buildingId={}, hostId={}, level={}, name='{}'",
                floorId, buildingId, hostId, request.getLevel(), request.getName());

        // 1. Kiểm tra tòa nhà tồn tại, thuộc quyền quản lý của Host và còn khả dụng (Ngoại lệ 4d)
        verifyActiveBuildingOwnership(buildingId, hostId);

        // 2. Kiểm tra tầng tồn tại và thuộc tòa nhà (Ngoại lệ 8b.c)
        Floor floor = floorRepository.findByIdAndBuildingId(floorId, buildingId)
                .orElseThrow(() -> {
                    log.warn("Không tìm thấy floorId={} thuộc buildingId={}", floorId, buildingId);
                    return new ResourceNotFoundException(PropertyMessages.FLOOR_INVALID, "floorId");
                });

        if (!java.util.Objects.equals(floor.getVersion(), request.getVersion())) {
            throw new ConflictException(PropertyMessages.FLOOR_VERSION_CONFLICT);
        }

        // 3. Kiểm tra trùng cấp tầng với tầng khác trong cùng tòa nhà (Ngoại lệ 11b.c)
        if (floorRepository.existsByBuildingIdAndLevelAndIdNot(buildingId, request.getLevel(), floorId)) {
            log.warn("Cấp tầng {} đã tồn tại ở tầng khác trong buildingId={}", request.getLevel(), buildingId);
            throw new DuplicateResourceException(Map.of("level", PropertyMessages.FLOOR_LEVEL_DUPLICATE));
        }

        // 4. Cập nhật thông tin tầng
        floor.update(request.getName().trim(), request.getLevel());

        try {
            Floor updated = floorRepository.saveAndFlush(floor);
            log.info("Cập nhật tầng thành công: floorId={}", updated.getId());
            return FloorResponse.from(updated);
        } catch (org.springframework.dao.OptimisticLockingFailureException stale) {
            throw new ConflictException(PropertyMessages.FLOOR_VERSION_CONFLICT);
        } catch (ConflictException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi khi cập nhật tầng floorId={}: {}", floorId, e.getMessage(), e);
            throw new PropertyOperationException(PropertyMessages.FLOOR_UPDATE_FAILED, e);
        }
    }

    private Building verifyActiveBuildingOwnership(UUID buildingId, UUID hostId) {
        Building building = verifyBuildingOwnership(buildingId, hostId);
        if (!Boolean.TRUE.equals(building.getActive())
                || (building.getArea() != null && Boolean.FALSE.equals(building.getArea().getActive()))) {
            log.warn("Tòa nhà buildingId={} đã ngừng hoạt động hoặc khu vực không khả dụng (hostId={})", buildingId, hostId);
            throw new ResourceNotFoundException(PropertyMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN);
        }
        return building;
    }

    private Building verifyBuildingOwnership(UUID buildingId, UUID hostId) {
        if (buildingId == null) {
            throw new ResourceNotFoundException(PropertyMessages.BUILDING_REQUIRED);
        }
        return buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)
                .orElseThrow(() -> {
                    log.warn("Tòa nhà buildingId={} không tồn tại hoặc không thuộc hostId={}", buildingId, hostId);
                    return new ResourceNotFoundException(PropertyMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN);
                });
    }

    private SessionIdentity getCurrentSessionIdentity() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof SessionIdentity identity)) {
            throw new AuthFailure(HttpStatus.UNAUTHORIZED, PropertyMessages.SESSION_INVALID);
        }
        if (identity.principal() == null || identity.principal().hostId() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, PropertyMessages.FORBIDDEN);
        }
        return identity;
    }

    private UUID getCurrentHostId() {
        return getCurrentSessionIdentity().principal().hostId();
    }
}

