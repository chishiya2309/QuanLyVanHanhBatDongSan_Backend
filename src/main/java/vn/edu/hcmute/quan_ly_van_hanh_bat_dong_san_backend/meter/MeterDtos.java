package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public final class MeterDtos {
    public record Scope(List<UUID> periodIds, UUID buildingId, List<UUID> roomIds) {}
    public record Page<T>(List<T> items, long total, int page, int size) {}
    public record Period(UUID id, UUID tenancyId, UUID roomId, String roomCode, UUID buildingId,
            LocalDate fromDate, LocalDate toDate, LocalDate cycleStart, LocalDate cycleEnd, String status) {}
    public record Item(UUID requirementId, UUID periodId, UUID roomServiceId, UUID roomId, String roomCode,
            UUID buildingId, String buildingName, String serviceName, String unit, LocalDate fromDate, LocalDate toDate,
            LocalDate cycleStart, LocalDate cycleEnd, String periodStatus, UUID readingId, BigDecimal startIndex,
            BigDecimal endIndex, BigDecimal consumption, String startSource, UUID sourceId,
            boolean initialStartAllowed, boolean canCreate, boolean canUpdate, String blockedReason, String version) {}
    public record PendingRoom(UUID roomId, String roomCode, UUID buildingId, List<UUID> missingRequirementIds) {}
    public record Progress(int required, int completed, int pending, List<UUID> pendingRoomIds, List<PendingRoom> pendingRooms) {}
    public record Result(int index, UUID periodId, UUID roomServiceId, String state, Item saved,
            Integer status, String code, String message) {}
    public record BatchResult(String outcome, int saved, int failed, List<Result> results) {}
    private MeterDtos() {}
}
