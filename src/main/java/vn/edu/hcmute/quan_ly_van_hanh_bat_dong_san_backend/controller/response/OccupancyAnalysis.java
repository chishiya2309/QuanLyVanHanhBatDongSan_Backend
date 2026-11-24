package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record OccupancyAnalysis(
        LocalDate asOfDate, Instant generatedAt, LocalDate fromDate, LocalDate toDate,
        int totalRooms, @Schema(nullable = true) Integer activeRooms,
        @Schema(nullable = true) Integer occupiedRooms, @Schema(nullable = true) Integer roomsWithoutEffectiveLease,
        @Schema(nullable = true) Integer unavailableRooms, @Schema(nullable = true) BigDecimal occupancyRate,
        DataStatus dataStatus, List<Building> byBuilding, List<TimePoint> series,
        TrendStatus trendStatus, String trendMessage, List<Warning> warnings) {

    public enum DataStatus { COMPLETE, INCOMPLETE }

    public enum TrendStatus { COMPLETE, PARTIAL, MISSING_DATA, ERROR }

    public enum PointStatus { COMPLETE, MISSING_DATA, NO_ACTIVE_ROOM_DAYS }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Building(UUID buildingId, String buildingName, String areaName, int totalRooms,
                           @Schema(nullable = true) Integer activeRooms, @Schema(nullable = true) Integer occupiedRooms,
                           @Schema(nullable = true) Integer roomsWithoutEffectiveLease,
                           @Schema(nullable = true) Integer unavailableRooms,
                           @Schema(nullable = true) BigDecimal rate, DataStatus dataStatus) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record TimePoint(String month, @Schema(nullable = true) BigDecimal occupancyRate,
                            PointStatus dataStatus, boolean partialMonth) {}

    public record Warning(UUID buildingId, String code, int count) {}
}
