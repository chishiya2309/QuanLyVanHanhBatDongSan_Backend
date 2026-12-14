package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FieldValidationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateRoomRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateRoomRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomDetailResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PropertyOperationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Building;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Floor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Room;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BuildingRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FloorRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RoomRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PackageLimitService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomOccupancyChecker;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomService;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStateRecord;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RoomStateRecordRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class RoomServiceImpl implements RoomService {

    private final RoomRepository roomRepository;
    private final RoomStateRecordRepository roomStateRecords;
    private final FloorRepository floorRepository;
    private final BuildingRepository buildingRepository;
    private final HostRepository hostRepository;
    private final PackageLimitService packageLimitService;
    private final RoomOccupancyChecker roomOccupancyChecker;
    private final vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomServiceApplicationService serviceApplications;

    @Override
    public List<RoomResponse> getRoomsByBuilding(UUID buildingId) {
        UUID hostId = getCurrentHostId();
        log.info("Lấy danh sách phòng cho buildingId={}, hostId={}", buildingId, hostId);

        // Kiểm tra quyền sở hữu tòa nhà (Ngoại lệ 4d)
        verifyBuildingOwnership(buildingId, hostId);

        try {
            List<Room> rooms = roomRepository.findAllByFloor_Building_IdOrderByFloor_LevelAscCodeAsc(buildingId);
            return rooms.stream()
                    .map(room -> RoomResponse.from(room, determineRoomStatus(room)))
                    .toList();
        } catch (Exception e) {
            log.error("Lỗi khi tải danh sách phòng cho buildingId={}: {}", buildingId, e.getMessage(), e);
            throw new PropertyOperationException(PropertyMessages.LOAD_ROOMS_FAILED, e);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RoomResponse createRoom(UUID buildingId, CreateRoomRequest request) {
        UUID hostId = getCurrentHostId();
        log.info("Bắt đầu khai báo phòng mới: buildingId={}, floorId={}, code='{}', name='{}', hostId={}",
                buildingId, request.getFloorId(), request.getCode(), request.getName(), hostId);

        // 1. Khóa bản ghi Host (PESSIMISTIC_WRITE) để đồng bộ hóa và chống Race Condition khi tạo đồng thời
        Host host = hostRepository.findByIdForUpdate(hostId)
                .orElseThrow(() -> new ResourceNotFoundException(PropertyMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN));

        // 2. Xác minh tòa nhà tồn tại, thuộc quyền quản lý của Host và còn khả dụng (Ngoại lệ 4d)
        verifyActiveBuildingOwnership(buildingId, hostId);

        // 3. Xác minh tầng tồn tại và thuộc đúng tòa nhà đã chọn (Ngoại lệ 10c)
        Floor floor = floorRepository.findByIdAndBuildingId(request.getFloorId(), buildingId)
                .orElseThrow(() -> {
                    log.warn("Tầng floorId={} không tồn tại hoặc không thuộc buildingId={}",
                            request.getFloorId(), buildingId);
                    return new ResourceNotFoundException(PropertyMessages.FLOOR_INVALID, "floorId");
                });

        if (!floor.getLevel().equals(request.getExpectedFloorLevel())) {
            throw new ConflictException(PropertyMessages.FLOOR_LEVEL_CHANGED);
        }

        validatePrices(request.getDefaultRent(), request.getDefaultDeposit(), null);

        // 4. Kiểm tra trùng mã phòng trong cùng tầng (Ngoại lệ 11c)
        String normalizedCode = request.getCode().trim();
        if (roomRepository.existsByFloorIdAndCodeIgnoreCase(request.getFloorId(), normalizedCode)) {
            log.warn("Mã phòng '{}' đã tồn tại trong floorId={}", normalizedCode, request.getFloorId());
            throw new ConflictException(PropertyMessages.ROOM_CODE_DUPLICATE);
        }

        // 5. Thực hiện UC86 – Kiểm tra hạn mức phòng của Host (Ngoại lệ 11d)
        long currentRoomCount = roomRepository.countByFloor_Building_Area_Host_Id(hostId);
        packageLimitService.validateCanCreateRoom(host, currentRoomCount);

        // 6. Tạo thực thể Room mới (mặc định maintenance = false, trạng thái ban đầu VACANT)
        Room room = Room.builder()
                .floor(floor)
                .code(normalizedCode)
                .name(request.getName().trim())
                .area(request.getArea())
                .defaultRent(request.getDefaultRent())
                .defaultDeposit(request.getDefaultDeposit())
                .maintenance(false)
                .build();

        try {
            var defaults = serviceApplications.prepare(buildingId);
            room.setCreatedAt(defaults.at());
            Room saved = roomRepository.saveAndFlush(room);
            roomStateRecords.save(RoomStateRecord.builder()
                    .room(saved)
                    .fromStatus(RoomStatus.VACANT)
                    .toStatus(RoomStatus.VACANT)
                    .changedAt(defaults.at())
                    .reason("Khởi tạo phòng")
                    .build());
            serviceApplications.apply(saved, defaults);
            log.info("Thêm phòng thành công: roomId={}, code='{}', floorId={}, buildingId={}",
                    saved.getId(), saved.getCode(), floor.getId(), buildingId);
            return RoomResponse.from(saved, RoomStatus.VACANT);
        } catch (ConflictException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi khi lưu phòng mới: {}", e.getMessage(), e);
            throw new PropertyOperationException(PropertyMessages.ROOM_CREATE_FAILED, e);
        }
    }

    @Override
    public RoomDetailResponse getRoomDetail(UUID buildingId, UUID roomId) {
        UUID hostId = getCurrentHostId();
        log.info("Lấy chi tiết phòng: buildingId={}, roomId={}, hostId={}", buildingId, roomId, hostId);

        // Xác minh tòa nhà thuộc quyền quản lý của Host (Ngoại lệ 4d)
        verifyBuildingOwnership(buildingId, hostId);

        // Tìm phòng và xác minh quyền sở hữu của Host (Ngoại lệ 4c)
        Room room = findRoomOwnedByHost(roomId, hostId);

        // Xác minh quan hệ phân cấp phòng - tòa nhà (Ngoại lệ 10c)
        verifyRoomHierarchy(room, buildingId);

        boolean hasActive = roomOccupancyChecker.hasActiveContractOrReservation(roomId);
        RoomStatus status = determineRoomStatus(room);
        return RoomDetailResponse.from(room, status, hasActive);
    }

    @Override
    public RoomDetailResponse getRoomDetail(UUID roomId) {
        UUID hostId = getCurrentHostId();
        log.info("Lấy chi tiết phòng trực tiếp: roomId={}, hostId={}", roomId, hostId);

        // Tìm phòng và xác minh quyền sở hữu của Host (Ngoại lệ 4c)
        Room room = findRoomOwnedByHost(roomId, hostId);

        boolean hasActive = roomOccupancyChecker.hasActiveContractOrReservation(roomId);
        RoomStatus status = determineRoomStatus(room);
        return RoomDetailResponse.from(room, status, hasActive);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RoomResponse updateRoom(UUID buildingId, UUID roomId, UpdateRoomRequest request) {
        UUID hostId = getCurrentHostId();
        log.info("Bắt đầu cập nhật phòng: buildingId={}, roomId={}, hostId={}", buildingId, roomId, hostId);

        // Xác minh tòa nhà thuộc quyền quản lý của Host (Ngoại lệ 4d)
        verifyBuildingOwnership(buildingId, hostId);

        // Tìm phòng và xác minh quyền sở hữu của Host (Ngoại lệ 4c)
        Room room = findRoomOwnedByHost(roomId, hostId);

        // Xác minh quan hệ phân cấp phòng - tòa nhà (Ngoại lệ 10c)
        verifyRoomHierarchy(room, buildingId);

        return processUpdateRoom(room, request);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RoomResponse updateRoom(UUID roomId, UpdateRoomRequest request) {
        UUID hostId = getCurrentHostId();
        log.info("Bắt đầu cập nhật phòng trực tiếp: roomId={}, hostId={}", roomId, hostId);

        // Tìm phòng và xác minh quyền sở hữu của Host (Ngoại lệ 4c)
        Room room = findRoomOwnedByHost(roomId, hostId);

        return processUpdateRoom(room, request);
    }

    private static final BigDecimal MAX_PRICE = BigDecimal.valueOf(999_999_999_999L);

    private static void validatePrices(BigDecimal rent, BigDecimal deposit, Room existing) {
        validatePrice("defaultRent", "Giá thuê", rent, existing == null ? null : existing.getDefaultRent());
        validatePrice("defaultDeposit", "Tiền cọc", deposit, existing == null ? null : existing.getDefaultDeposit());
    }

    private static void validatePrice(String field, String label, BigDecimal amount, BigDecimal previous) {
        // Keep legacy prices when editing unrelated fields.
        if (previous != null && previous.compareTo(amount) == 0) return;
        if (amount.compareTo(MAX_PRICE) > 0) {
            throw new FieldValidationException(field, label + " vượt quá giới hạn cho phép. Vui lòng nhập tối đa 999.999.999.999 đồng.");
        }
    }

    private RoomResponse processUpdateRoom(Room room, UpdateRoomRequest request) {
        // Ngoại lệ 10e: Kiểm tra các trường cấm thay đổi
        if (request.hasDisallowedFields()) {
            log.warn("Yêu cầu cập nhật phòng roomId={} chứa trường cấm thay đổi", room.getId());
            throw new BadRequestException(PropertyMessages.ROOM_DISALLOWED_FIELD_CHANGE);
        }

        validatePrices(request.getDefaultRent(), request.getDefaultDeposit(), room);
        UUID roomId = room.getId();
        boolean hasActive = roomOccupancyChecker.hasActiveContractOrReservation(roomId);

        if (hasActive) {
            // Ngoại lệ 10d: Nếu có hợp đồng/giữ chỗ còn hiệu lực, chỉ cho phép cập nhật giá thuê và tiền cọc mặc định
            boolean codeChanged = request.getCode() != null
                    && !request.getCode().trim().equalsIgnoreCase(room.getCode());
            boolean nameChanged = request.getName() != null
                    && !request.getName().trim().equals(room.getName());
            boolean areaChanged = request.getArea() != null
                    && request.getArea().compareTo(room.getArea()) != 0;

            if (codeChanged || nameChanged || areaChanged) {
                log.warn("Từ chối cập nhật phòng roomId={} vì đang có hợp đồng/giữ chỗ nhưng cố sửa thông tin cơ bản", roomId);
                throw new ConflictException(PropertyMessages.ROOM_RESTRICTED_EDIT_CONFLICT);
            }

            room.updatePricingOnly(request.getDefaultRent(), request.getDefaultDeposit());
        } else {
            // Ngoại lệ 9d: Kiểm tra trùng mã phòng trong cùng tầng
            String newCode = (request.getCode() != null && !request.getCode().isBlank())
                    ? request.getCode().trim()
                    : room.getCode();

            if (!newCode.equalsIgnoreCase(room.getCode())) {
                if (roomRepository.existsByFloorIdAndCodeIgnoreCaseAndIdNot(room.getFloor().getId(), newCode, roomId)) {
                    log.warn("Mã phòng '{}' đã tồn tại trong floorId={}", newCode, room.getFloor().getId());
                    throw new ConflictException(PropertyMessages.ROOM_CODE_DUPLICATE);
                }
            }

            String newName = (request.getName() != null && !request.getName().isBlank())
                    ? request.getName().trim()
                    : room.getName();
            BigDecimal newArea = request.getArea() != null ? request.getArea() : room.getArea();

            room.updateFull(newCode, newName, newArea, request.getDefaultRent(), request.getDefaultDeposit());
        }

        try {
            Room saved = roomRepository.save(room);
            log.info("Cập nhật phòng thành công: roomId={}, code='{}'", saved.getId(), saved.getCode());
            return RoomResponse.from(saved, determineRoomStatus(saved));
        } catch (ConflictException | BadRequestException | ResourceNotFoundException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi khi lưu cập nhật phòng roomId={}: {}", roomId, e.getMessage(), e);
            throw new PropertyOperationException(PropertyMessages.ROOM_UPDATE_FAILED, e);
        }
    }

    private Room findRoomOwnedByHost(UUID roomId, UUID hostId) {
        if (roomId == null) {
            throw new ResourceNotFoundException(PropertyMessages.ROOM_NOT_FOUND_OR_FORBIDDEN);
        }
        return roomRepository.findByIdAndHostId(roomId, hostId)
                .orElseThrow(() -> {
                    log.warn("Phòng roomId={} không tồn tại hoặc không thuộc hostId={}", roomId, hostId);
                    return new ResourceNotFoundException(PropertyMessages.ROOM_NOT_FOUND_OR_FORBIDDEN);
                });
    }

    private void verifyRoomHierarchy(Room room, UUID buildingId) {
        if (room.getFloor() == null || room.getFloor().getBuilding() == null
                || !buildingId.equals(room.getFloor().getBuilding().getId())) {
            log.warn("Phòng roomId={} không thuộc tòa nhà buildingId={}", room.getId(), buildingId);
            throw new BadRequestException(PropertyMessages.ROOM_HIERARCHY_INVALID);
        }
    }

    private RoomStatus determineRoomStatus(Room room) {
        if (Boolean.TRUE.equals(room.getMaintenance())) {
            return RoomStatus.MAINTENANCE;
        }
        if (roomOccupancyChecker.hasActiveTenancy(room.getId())) {
            return RoomStatus.OCCUPIED;
        }
        if (roomOccupancyChecker.hasActiveReservation(room.getId())) {
            return RoomStatus.RESERVED;
        }
        // Khi mới tạo và chưa có hợp đồng thuê/đặt cọc, phòng ở trạng thái VACANT (Đang trống)
        return RoomStatus.VACANT;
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
