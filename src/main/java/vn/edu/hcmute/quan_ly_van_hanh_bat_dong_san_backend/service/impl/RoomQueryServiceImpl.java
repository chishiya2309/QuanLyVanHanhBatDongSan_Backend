package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.RoomFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PropertyOperationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomOccupancyChecker;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomQueryService;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class RoomQueryServiceImpl implements RoomQueryService {

    private final RoomRepository roomRepository;
    private final FloorRepository floorRepository;
    private final BuildingRepository buildingRepository;
    private final AreaRepository areaRepository;
    private final RoomStateRecordRepository roomStateRecordRepository;
    private final RoomOccupancyChecker roomOccupancyChecker;

    @Override
    public List<RoomSearchItemResponse> searchRooms(RoomFilterRequest filter) {
        UUID hostId = getCurrentHostId();
        log.info("Bắt đầu tra cứu phòng: hostId={}, filter={}", hostId, filter);

        // 1. Kiểm tra tính hợp lệ của quan hệ phân cấp điều kiện lọc (Ngoại lệ 6e)
        validateFilterHierarchy(filter, hostId);

        // 2. Kiểm tra tính hợp lệ của tham số trạng thái (Ngoại lệ 6f)
        String statusFilter = null;
        if (filter != null && filter.getStatus() != null && !filter.getStatus().isBlank()) {
            statusFilter = filter.getStatus().trim().toUpperCase();
            try {
                RoomStatus.valueOf(statusFilter);
            } catch (IllegalArgumentException e) {
                log.warn("Trạng thái lọc '{}' không hợp lệ", filter.getStatus());
                throw new BadRequestException(PropertyMessages.FILTER_STATUS_INVALID);
            }
        }

        try {
            String keyword = (filter != null && filter.getKeyword() != null && !filter.getKeyword().isBlank())
                    ? filter.getKeyword().trim()
                    : null;
            UUID areaId = filter != null ? filter.getAreaId() : null;
            UUID buildingId = filter != null ? filter.getBuildingId() : null;
            UUID floorId = filter != null ? filter.getFloorId() : null;

            // Truy xuất danh sách phòng kèm phân cấp
            List<Room> rooms = roomRepository.searchRooms(hostId, areaId, buildingId, floorId, keyword);

            // Tính toán trạng thái động và áp dụng bộ lọc status nếu có
            final String finalStatusFilter = statusFilter;
            return rooms.stream()
                    .map(room -> {
                        RoomStatus dynamicStatus = determineDynamicStatus(room);
                        return RoomSearchItemResponse.from(room, dynamicStatus);
                    })
                    .filter(item -> {
                        if (finalStatusFilter == null) {
                            return true;
                        }
                        if ("MAINTENANCE".equals(finalStatusFilter)) {
                            // Lọc MAINTENANCE: lấy tất cả các phòng đang bảo trì (kể cả vừa thuê vừa bảo trì)
                            return Boolean.TRUE.equals(item.getIsMaintenance()) || item.getStatus() == RoomStatus.MAINTENANCE;
                        }
                        return item.getStatus() != null && item.getStatus().name().equals(finalStatusFilter);
                    })
                    .toList();

        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi khi tra cứu danh sách phòng: {}", e.getMessage(), e);
            throw new PropertyOperationException(PropertyMessages.CANNOT_LOAD_ROOMS, e);
        }
    }

    @Override
    public BuildingOverviewResponse getBuildingOverview(UUID buildingId) {
        UUID hostId = getCurrentHostId();
        log.info("Lấy tổng quan tòa nhà: buildingId={}, hostId={}", buildingId, hostId);

        if (buildingId == null) {
            throw new ResourceNotFoundException(PropertyMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN);
        }

        // Xác minh quyền sở hữu tòa nhà (Ngoại lệ 7a.e)
        Building building = buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)
                .orElseThrow(() -> {
                    log.warn("Tòa nhà buildingId={} không tồn tại hoặc không thuộc hostId={}", buildingId, hostId);
                    return new ResourceNotFoundException(PropertyMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN);
                });

        try {
            // Lấy toàn bộ tầng thuộc tòa nhà theo level ASC
            List<Floor> floors = floorRepository.findAllByBuildingIdOrderByLevelAsc(buildingId);

            // Lấy toàn bộ phòng thuộc tòa nhà theo level ASC và code ASC
            List<Room> rooms = roomRepository.findAllByFloor_Building_IdOrderByFloor_LevelAscCodeAsc(buildingId);

            // Gom nhóm phòng theo từng tầng
            Map<UUID, List<Room>> roomsByFloor = rooms.stream()
                    .filter(r -> r.getFloor() != null)
                    .collect(Collectors.groupingBy(r -> r.getFloor().getId()));

            List<FloorOverviewResponse> floorResponses = floors.stream()
                    .map(floor -> {
                        List<Room> floorRooms = roomsByFloor.getOrDefault(floor.getId(), List.of());
                        List<RoomOverviewItemResponse> roomResponses = floorRooms.stream()
                                .map(r -> RoomOverviewItemResponse.from(r, determineDynamicStatus(r)))
                                .toList();
                        return FloorOverviewResponse.from(floor, roomResponses);
                    })
                    .toList();

            return BuildingOverviewResponse.from(building, floorResponses);

        } catch (Exception e) {
            log.error("Lỗi khi tải tổng quan phòng theo tầng: {}", e.getMessage(), e);
            throw new PropertyOperationException(PropertyMessages.CANNOT_LOAD_OVERVIEW, e);
        }
    }

    @Override
    public RoomDetailOverviewResponse getRoomDetail(UUID roomId) {
        UUID hostId = getCurrentHostId();
        log.info("Lấy chi tiết phòng (UC15): roomId={}, hostId={}", roomId, hostId);

        if (roomId == null) {
            throw new ResourceNotFoundException(PropertyMessages.ROOM_NOT_FOUND_OR_FORBIDDEN);
        }

        // Xác minh phòng thuộc quyền quản lý của Host (Ngoại lệ 12b.e)
        Room room = roomRepository.findByIdAndHostIdWithHierarchy(roomId, hostId)
                .orElseThrow(() -> {
                    log.warn("Phòng roomId={} không tồn tại hoặc không thuộc hostId={}", roomId, hostId);
                    return new ResourceNotFoundException(PropertyMessages.ROOM_NOT_FOUND_OR_FORBIDDEN);
                });

        try {
            RoomStatus status = determineDynamicStatus(room);
            return RoomDetailOverviewResponse.from(room, status);
        } catch (Exception e) {
            log.error("Lỗi khi tải thông tin chi tiết phòng roomId={}: {}", roomId, e.getMessage(), e);
            throw new PropertyOperationException(PropertyMessages.CANNOT_LOAD_ROOM_DETAIL, e);
        }
    }

    @Override
    public RoomHistoryResponse getRoomHistory(UUID roomId) {
        UUID hostId = getCurrentHostId();
        log.info("Lấy lịch sử phòng: roomId={}, hostId={}", roomId, hostId);

        if (roomId == null) {
            throw new ResourceNotFoundException(PropertyMessages.ROOM_NOT_FOUND_OR_FORBIDDEN);
        }

        // Xác minh phòng thuộc quyền quản lý của Host (Ngoại lệ 12b.e)
        Room room = roomRepository.findByIdAndHostId(roomId, hostId)
                .orElseThrow(() -> {
                    log.warn("Phòng roomId={} không tồn tại hoặc không thuộc hostId={}", roomId, hostId);
                    return new ResourceNotFoundException(PropertyMessages.ROOM_NOT_FOUND_OR_FORBIDDEN);
                });

        try {
            // Nhóm 1: Lịch sử lưu trú / hợp đồng (rỗng ở giai đoạn hiện tại)
            List<TenancyHistoryItemResponse> tenancyHistory = new ArrayList<>();

            // Nhóm 2: Lịch sử biến động trạng thái phòng
            List<RoomStateRecord> stateRecords = roomStateRecordRepository.findAllByRoomIdOrderByChangedAtDesc(roomId);
            List<RoomStateHistoryItemResponse> stateHistory = stateRecords.stream()
                    .map(RoomStateHistoryItemResponse::from)
                    .toList();

            return RoomHistoryResponse.builder()
                    .roomId(room.getId())
                    .roomCode(room.getCode())
                    .tenancyHistory(tenancyHistory)
                    .stateHistory(stateHistory)
                    .build();

        } catch (Exception e) {
            log.error("Lỗi khi tải lịch sử phòng roomId={}: {}", roomId, e.getMessage(), e);
            throw new PropertyOperationException(PropertyMessages.CANNOT_LOAD_ROOM_HISTORY, e);
        }
    }

    private void validateFilterHierarchy(RoomFilterRequest filter, UUID hostId) {
        if (filter == null) {
            return;
        }

        // 1. Nếu có areaId: kiểm tra khu vực tồn tại và thuộc host
        if (filter.getAreaId() != null) {
            boolean areaExists = areaRepository.findByIdAndHostId(filter.getAreaId(), hostId).isPresent();
            if (!areaExists) {
                log.warn("Khu vực areaId={} không tồn tại hoặc không thuộc hostId={}", filter.getAreaId(), hostId);
                throw new BadRequestException(PropertyMessages.FILTER_CONDITION_INVALID);
            }
        }

        // 2. Nếu có buildingId: kiểm tra tòa nhà tồn tại và thuộc host
        if (filter.getBuildingId() != null) {
            Building building = buildingRepository.findByIdAndArea_Host_Id(filter.getBuildingId(), hostId)
                    .orElseThrow(() -> {
                        log.warn("Tòa nhà buildingId={} không thuộc hostId={}", filter.getBuildingId(), hostId);
                        return new BadRequestException(PropertyMessages.FILTER_CONDITION_INVALID);
                    });
            // Nếu có cả areaId: kiểm tra building có thuộc areaId không
            if (filter.getAreaId() != null && !filter.getAreaId().equals(building.getArea().getId())) {
                log.warn("Tòa nhà buildingId={} không thuộc areaId={}", filter.getBuildingId(), filter.getAreaId());
                throw new BadRequestException(PropertyMessages.FILTER_CONDITION_INVALID);
            }
        }

        // 3. Nếu có floorId: kiểm tra tầng tồn tại và thuộc host
        if (filter.getFloorId() != null) {
            Floor floor = floorRepository.findByIdAndBuilding_Area_Host_Id(filter.getFloorId(), hostId)
                    .orElseThrow(() -> {
                        log.warn("Tầng floorId={} không thuộc hostId={}", filter.getFloorId(), hostId);
                        return new BadRequestException(PropertyMessages.FILTER_CONDITION_INVALID);
                    });
            // Nếu có buildingId: kiểm tra floor có thuộc buildingId không
            if (filter.getBuildingId() != null && !filter.getBuildingId().equals(floor.getBuilding().getId())) {
                log.warn("Tầng floorId={} không thuộc buildingId={}", filter.getFloorId(), filter.getBuildingId());
                throw new BadRequestException(PropertyMessages.FILTER_CONDITION_INVALID);
            }
            // Nếu có areaId: kiểm tra floor có thuộc areaId không
            if (filter.getAreaId() != null && !filter.getAreaId().equals(floor.getBuilding().getArea().getId())) {
                log.warn("Tầng floorId={} không thuộc areaId={}", filter.getFloorId(), filter.getAreaId());
                throw new BadRequestException(PropertyMessages.FILTER_CONDITION_INVALID);
            }
        }
    }

    private RoomStatus determineDynamicStatus(Room room) {
        UUID roomId = room.getId();
        if (roomOccupancyChecker.hasActiveTenancy(roomId)) {
            return RoomStatus.OCCUPIED;
        }
        if (roomOccupancyChecker.hasActiveReservation(roomId)) {
            return RoomStatus.RESERVED;
        }
        if (Boolean.TRUE.equals(room.getMaintenance())) {
            return RoomStatus.MAINTENANCE;
        }
        return RoomStatus.VACANT;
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

