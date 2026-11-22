package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OccupancyDto(
        Instant generatedAt,
        int totalRooms,
        int occupiedRooms,
        int availableVacantRooms,
        int unavailableRooms,
        @Schema(description = "Tỷ lệ phần trăm trên quỹ phòng khai thác", nullable = true)
        BigDecimal vacancyRate,
        @Schema(description = "Giá thuê tiềm năng theo giá niêm yết, đơn vị VNĐ/tháng")
        BigDecimal vacantRentPotential,
        List<BuildingOccupancy> byBuilding,
        RoomPage availableRooms,
        List<Warning> warnings,
        OccupancyAnalysis occupancyAnalysis) {

    public record BuildingOccupancy(UUID buildingId, String buildingName, int availableVacantRooms,
                                    BigDecimal vacantRentPotential) {}

    public record RoomPage(List<RoomItem> items, int page, int size, int totalElements, int totalPages) {}

    public record RoomItem(UUID roomId, String code, String name, UUID buildingId, String buildingName,
                           UUID areaId, String areaName, BigDecimal area, BigDecimal defaultRent,
                           @Schema(nullable = true) Long daysVacant) {}

    public record Warning(
            @Schema(allowableValues = {"INVALID_DEFAULT_RENT", "UNKNOWN_VACANT_SINCE", "ROOM_STATE_CONFLICT", "UNKNOWN_ROOM_STATUS"})
            String code,
            @Schema(description = "Số phòng gặp vấn đề trong toàn bộ phạm vi lọc") int count) {}
}
