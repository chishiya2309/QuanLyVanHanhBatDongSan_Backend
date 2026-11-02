package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateRoomRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomService;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class RoomServiceImpl implements RoomService {

    private final RoomRepository roomRepository;
    private final FloorRepository floorRepository;
    private final BuildingRepository buildingRepository;
    private final HostRepository hostRepository;
    private final PackageLimitService packageLimitService;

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

        // 2. Xác minh tòa nhà thuộc quyền quản lý của Host (Ngoại lệ 4d)
        verifyBuildingOwnership(buildingId, hostId);

        // 3. Xác minh tầng tồn tại và thuộc đúng tòa nhà đã chọn (Ngoại lệ 10c)
        Floor floor = floorRepository.findByIdAndBuildingId(request.getFloorId(), buildingId)
                .orElseThrow(() -> {
                    log.warn("Tầng floorId={} không tồn tại hoặc không thuộc buildingId={}",
                            request.getFloorId(), buildingId);
                    return new ResourceNotFoundException(PropertyMessages.FLOOR_INVALID);
                });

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
            Room saved = roomRepository.save(room);
            log.info("Thêm phòng thành công: roomId={}, code='{}', floorId={}, buildingId={}",
                    saved.getId(), saved.getCode(), floor.getId(), buildingId);
            return RoomResponse.from(saved, RoomStatus.VACANT);
        } catch (ConflictException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi khi lưu phòng mới roomId: {}", e.getMessage(), e);
            throw new PropertyOperationException(PropertyMessages.ROOM_CREATE_FAILED, e);
        }
    }

    private RoomStatus determineRoomStatus(Room room) {
        if (Boolean.TRUE.equals(room.getMaintenance())) {
            return RoomStatus.MAINTENANCE;
        }
        // Khi mới tạo và chưa có hợp đồng thuê/đặt cọc, phòng ở trạng thái VACANT (Đang trống)
        return RoomStatus.VACANT;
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

