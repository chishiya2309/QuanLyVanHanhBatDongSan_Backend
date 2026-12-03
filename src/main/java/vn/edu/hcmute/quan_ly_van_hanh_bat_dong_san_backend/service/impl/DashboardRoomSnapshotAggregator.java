package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DashboardMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardBlock;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardChartsResponse.OccupancyChartPoint;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardSummaryResponse.RoomStatusKpi;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository.RoomRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository.StateRow;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.DashboardFilterValidator.REPORT_ZONE;

@Component
@RequiredArgsConstructor
class DashboardRoomSnapshotAggregator {

    private final OccupancyReportRepository occupancyRepository;

    record TimeBucket(
            String key,
            String label,
            LocalDate startDate,
            LocalDate endDate,
            boolean partialPeriod
    ) {}

    DashboardBlock<RoomStatusKpi> computeRoomStatusAt(UUID hostId, UUID areaId, UUID buildingId,
                                                      LocalDate asOfDate, LocalDate today,
                                                      Instant now, int expiryThresholdDays) {
        List<RoomRow> rooms = occupancyRepository.rooms(hostId, areaId, buildingId);
        if (rooms.isEmpty()) {
            return DashboardBlock.ok(
                    new RoomStatusKpi(asOfDate, 0, 0, 0, 0, 0, 0, expiryThresholdDays),
                    true,
                    List.of(expiringNote(expiryThresholdDays))
            );
        }

        SnapshotCounts counts = asOfDate.equals(today)
                ? computeCurrentSnapshot(hostId, rooms, asOfDate, now, expiryThresholdDays)
                : computeHistoricalSnapshot(hostId, areaId, buildingId, rooms, asOfDate, now, expiryThresholdDays);

        if (counts.insufficientHistory()) {
            return DashboardBlock.insufficientHistory(DashboardMessages.INSUFFICIENT_HISTORY);
        }

        RoomStatusKpi kpi = new RoomStatusKpi(
                asOfDate,
                counts.totalActive(),
                counts.occupied(),
                counts.vacant(),
                counts.reserved(),
                counts.maintenance(),
                counts.expiringSoon(),
                expiryThresholdDays
        );
        return DashboardBlock.ok(kpi, counts.totalActive() == 0, List.of(expiringNote(expiryThresholdDays)));
    }

    DashboardBlock<List<OccupancyChartPoint>> computeOccupancySeries(UUID hostId, UUID areaId, UUID buildingId,
                                                                     List<TimeBucket> buckets,
                                                                     LocalDate today, Instant now) {
        List<RoomRow> rooms = occupancyRepository.rooms(hostId, areaId, buildingId);
        if (rooms.isEmpty()) {
            List<OccupancyChartPoint> zeroPoints = buckets.stream()
                    .map(b -> new OccupancyChartPoint(
                            b.key(), b.label(), b.startDate(), b.endDate(), b.partialPeriod(),
                            0, 0, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), false))
                    .toList();
            return DashboardBlock.ok(zeroPoints, true, List.of());
        }

        boolean needsHistory = buckets.stream().anyMatch(b -> b.endDate().isBefore(today));
        LocalDate maxDay = buckets.getLast().endDate();
        Map<UUID, NavigableMap<Instant, Boolean>> activity = needsHistory
                ? loadActivityTimeline(hostId, areaId, buildingId, now)
                : Map.of();

        List<UUID> allRoomIds = rooms.stream().map(RoomRow::getRoomId).toList();
        Map<UUID, NavigableMap<Instant, RoomStatus>> stateTimelines = needsHistory
                ? loadStateTimelines(allRoomIds, now)
                : Map.of();
        Map<UUID, List<OccupancyLeasePeriods.Period>> leasePeriods =
                OccupancyLeasePeriods.load(occupancyRepository, hostId, allRoomIds, maxDay, now);
        Set<UUID> currentReserved = buckets.stream().anyMatch(b -> b.endDate().equals(today))
                ? new HashSet<>(occupancyRepository.reservedRooms(allRoomIds, hostId))
                : Set.of();

        List<OccupancyChartPoint> points = new ArrayList<>(buckets.size());
        for (TimeBucket bucket : buckets) {
            LocalDate pointDate = bucket.endDate();
            SnapshotCounts counts = pointDate.equals(today)
                    ? evaluateCurrentCounts(rooms, leasePeriods, currentReserved, pointDate, 0)
                    : evaluateHistoricalCounts(rooms, activity, stateTimelines, leasePeriods, pointDate, now, 0);

            if (counts.insufficientHistory()) {
                return DashboardBlock.insufficientHistory(DashboardMessages.INSUFFICIENT_HISTORY);
            }
            points.add(new OccupancyChartPoint(
                    bucket.key(),
                    bucket.label(),
                    bucket.startDate(),
                    bucket.endDate(),
                    bucket.partialPeriod(),
                    counts.occupied(),
                    counts.totalActive(),
                    occupancyRate(counts.occupied(), counts.totalActive()),
                    false
            ));
        }

        boolean empty = points.stream().allMatch(p -> p.activeRooms() == 0);
        return DashboardBlock.ok(points, empty, List.of());
    }

    private SnapshotCounts computeCurrentSnapshot(UUID hostId, List<RoomRow> rooms,
                                                  LocalDate today, Instant now, int thresholdDays) {
        List<UUID> roomIds = rooms.stream().map(RoomRow::getRoomId).toList();
        Map<UUID, List<OccupancyLeasePeriods.Period>> leases =
                OccupancyLeasePeriods.load(occupancyRepository, hostId, roomIds, today, now);
        Set<UUID> reserved = new HashSet<>(occupancyRepository.reservedRooms(roomIds, hostId));
        return evaluateCurrentCounts(rooms, leases, reserved, today, thresholdDays);
    }

    private SnapshotCounts evaluateCurrentCounts(List<RoomRow> rooms,
                                                 Map<UUID, List<OccupancyLeasePeriods.Period>> leases,
                                                 Set<UUID> reserved,
                                                 LocalDate today,
                                                 int thresholdDays) {
        long occupied = 0;
        long vacant = 0;
        long reservedCount = 0;
        long maintenance = 0;
        long expiringSoon = 0;

        for (RoomRow room : rooms) {
            if (!room.getAreaActive() || !room.getBuildingActive()) {
                continue;
            }
            List<OccupancyLeasePeriods.Period> activePeriods = leases.getOrDefault(room.getRoomId(), List.of())
                    .stream()
                    .filter(p -> p.current(today))
                    .toList();

            if (!activePeriods.isEmpty()) {
                occupied++;
                if (thresholdDays > 0 && isExpiringSoon(activePeriods, today, thresholdDays)) {
                    expiringSoon++;
                }
            } else if (room.getMaintenance()) {
                maintenance++;
            } else if (reserved.contains(room.getRoomId())) {
                reservedCount++;
            } else {
                vacant++;
            }
        }
        return new SnapshotCounts(occupied, vacant, reservedCount, maintenance, expiringSoon, false);
    }

    private SnapshotCounts computeHistoricalSnapshot(UUID hostId, UUID areaId, UUID buildingId,
                                                     List<RoomRow> rooms, LocalDate asOfDate,
                                                     Instant now, int thresholdDays) {
        Map<UUID, NavigableMap<Instant, Boolean>> activity = loadActivityTimeline(hostId, areaId, buildingId, now);
        List<UUID> roomIds = rooms.stream().map(RoomRow::getRoomId).toList();
        Map<UUID, NavigableMap<Instant, RoomStatus>> stateTimelines = loadStateTimelines(roomIds, now);
        Map<UUID, List<OccupancyLeasePeriods.Period>> leases =
                OccupancyLeasePeriods.load(occupancyRepository, hostId, roomIds, asOfDate, now);
        return evaluateHistoricalCounts(rooms, activity, stateTimelines, leases, asOfDate, now, thresholdDays);
    }

    private SnapshotCounts evaluateHistoricalCounts(List<RoomRow> rooms,
                                                    Map<UUID, NavigableMap<Instant, Boolean>> activity,
                                                    Map<UUID, NavigableMap<Instant, RoomStatus>> stateTimelines,
                                                    Map<UUID, List<OccupancyLeasePeriods.Period>> leases,
                                                    LocalDate day,
                                                    Instant now,
                                                    int thresholdDays) {
        Instant rawCutoff = day.plusDays(1).atStartOfDay(REPORT_ZONE).toInstant().minusNanos(1);
        Instant cutoff = rawCutoff.isAfter(now) ? now : rawCutoff;

        long occupied = 0;
        long vacant = 0;
        long reservedCount = 0;
        long maintenance = 0;
        long expiringSoon = 0;

        for (RoomRow room : rooms) {
            if (room.getCreatedAt().isAfter(cutoff)) {
                continue;
            }
            Boolean areaActive = at(activity.get(room.getAreaId()), cutoff);
            Boolean buildingActive = at(activity.get(room.getBuildingId()), cutoff);
            if (Boolean.FALSE.equals(areaActive) || Boolean.FALSE.equals(buildingActive)) {
                continue;
            }
            RoomStatus state = at(stateTimelines.get(room.getRoomId()), cutoff);
            if (areaActive == null || buildingActive == null || state == null) {
                return SnapshotCounts.missing();
            }

            List<OccupancyLeasePeriods.Period> roomPeriods = leases.getOrDefault(room.getRoomId(), List.of());
            List<OccupancyLeasePeriods.Period> activeAtCutoff = new ArrayList<>();
            for (OccupancyLeasePeriods.Period period : roomPeriods) {
                if (!period.valid() && period.assignmentStarted(day)) {
                    return SnapshotCounts.missing();
                }
                if (period.historical(day, cutoff)) {
                    activeAtCutoff.add(period);
                }
            }
            if (activeAtCutoff.size() > 1
                    || (activeAtCutoff.isEmpty() && state == OCCUPIED)
                    || (!activeAtCutoff.isEmpty() && state == VACANT)) {
                return SnapshotCounts.missing();
            }

            if (!activeAtCutoff.isEmpty()) {
                occupied++;
                if (thresholdDays > 0 && isExpiringSoon(activeAtCutoff, day, thresholdDays)) {
                    expiringSoon++;
                }
            } else if (state == MAINTENANCE) {
                maintenance++;
            } else if (state == RESERVED) {
                reservedCount++;
            } else {
                vacant++;
            }
        }
        return new SnapshotCounts(occupied, vacant, reservedCount, maintenance, expiringSoon, false);
    }

    /**
     * Resolves expected lease end date for expiring-soon calculation.
     * Extension point: prioritize tenant early-checkout notice once that feature is added;
     * currently prioritizes a scheduled TerminationRecord end date if present, then contract end date.
     */
    static LocalDate resolveExpectedEndDate(OccupancyLeasePeriods.Period period, LocalDate asOfDate) {
        LocalDate terminatedEnd = period.row().getEndedAt();
        if (terminatedEnd != null && !terminatedEnd.isBefore(asOfDate)) {
            return terminatedEnd;
        }
        return period.currentEnd();
    }

    private static boolean isExpiringSoon(List<OccupancyLeasePeriods.Period> activePeriods,
                                          LocalDate asOfDate, int thresholdDays) {
        LocalDate limit = asOfDate.plusDays(thresholdDays);
        for (OccupancyLeasePeriods.Period period : activePeriods) {
            LocalDate expectedEnd = resolveExpectedEndDate(period, asOfDate);
            if (expectedEnd != null && !expectedEnd.isBefore(asOfDate) && !expectedEnd.isAfter(limit)) {
                return true;
            }
        }
        return false;
    }

    private Map<UUID, NavigableMap<Instant, Boolean>> loadActivityTimeline(UUID hostId, UUID areaId,
                                                                           UUID buildingId, Instant now) {
        Map<UUID, NavigableMap<Instant, Boolean>> activity = new HashMap<>();
        for (var row : occupancyRepository.activity(hostId, areaId, buildingId, now)) {
            var events = activity.computeIfAbsent(row.getPropertyId(), ignored -> new TreeMap<>());
            if (events.containsKey(row.getChangedAt())
                    && !Boolean.valueOf(row.getActive()).equals(events.get(row.getChangedAt()))) {
                events.put(row.getChangedAt(), null);
            } else {
                events.put(row.getChangedAt(), row.getActive());
            }
        }
        return activity;
    }

    private Map<UUID, NavigableMap<Instant, RoomStatus>> loadStateTimelines(List<UUID> roomIds, Instant now) {
        Map<UUID, List<StateRow>> grouped = new HashMap<>();
        for (int start = 0; start < roomIds.size(); start += ReportServiceImpl.ROOM_BATCH_SIZE) {
            var batch = roomIds.subList(start, Math.min(start + ReportServiceImpl.ROOM_BATCH_SIZE, roomIds.size()));
            for (var row : occupancyRepository.stateHistory(batch, now)) {
                grouped.computeIfAbsent(row.getRoomId(), ignored -> new ArrayList<>()).add(row);
            }
        }
        Map<UUID, NavigableMap<Instant, RoomStatus>> result = new HashMap<>();
        for (var entry : grouped.entrySet()) {
            NavigableMap<Instant, RoomStatus> timeline = new TreeMap<>();
            RoomStatus previous = null;
            for (var event : entry.getValue()) {
                Instant changedAt = event.getChangedAt();
                if (timeline.containsKey(changedAt)) {
                    timeline.put(changedAt, null);
                } else {
                    if (previous != null && previous != event.getFromStatus()) {
                        timeline.put(timeline.lastKey(), null);
                    }
                    timeline.put(changedAt, event.getToStatus());
                }
                previous = event.getToStatus();
            }
            result.put(entry.getKey(), timeline);
        }
        return result;
    }

    private static <T> T at(NavigableMap<Instant, T> events, Instant cutoff) {
        var entry = events == null ? null : events.floorEntry(cutoff);
        return entry == null ? null : entry.getValue();
    }

    static BigDecimal occupancyRate(long occupied, long active) {
        if (active <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(occupied)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(active), 2, RoundingMode.HALF_UP);
    }

    private static String expiringNote(int thresholdDays) {
        return "Phòng sắp trống là chỉ số dự kiến tính theo hợp đồng dự kiến kết thúc trong "
                + thresholdDays + " ngày tính từ mốc báo cáo.";
    }

    private record SnapshotCounts(
            long occupied,
            long vacant,
            long reserved,
            long maintenance,
            long expiringSoon,
            boolean insufficientHistory
    ) {
        long totalActive() {
            return occupied + vacant + reserved + maintenance;
        }

        static SnapshotCounts missing() {
            return new SnapshotCounts(0, 0, 0, 0, 0, true);
        }
    }
}
