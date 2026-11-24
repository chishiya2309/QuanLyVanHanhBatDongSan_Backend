package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyAnalysis;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyAnalysis.Building;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyAnalysis.DataStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyAnalysis.PointStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyAnalysis.TimePoint;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyAnalysis.TrendStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyAnalysis.Warning;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository.BuildingRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository.HandoverRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository.RoomRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository.StateRow;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverType.MOVE_IN;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverType.MOVE_OUT;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus.*;

final class OccupancyAnalysisTotals {
    private final Map<UUID, Totals> buildings = new TreeMap<>();

    OccupancyAnalysisTotals(List<BuildingRow> rows) {
        rows.forEach(row -> buildings.put(row.getBuildingId(),
                new Totals(row.getBuildingId(), row.getBuildingName(), row.getAreaName())));
    }

    void add(RoomRow room, LocalDate day, List<OccupancyLeasePeriods.Period> periods,
             List<StateRow> states, List<HandoverRow> handovers) {
        var totals = buildings.get(room.getBuildingId());
        totals.total++;
        var effective = periods.stream().filter(period -> period.current(day))
                .map(period -> period.row().getTenancyId()).collect(Collectors.toSet());
        if (periods.stream().anyMatch(period -> period.row().getStatus() == RentalStatus.ACTIVE
                && period.assignmentStarted(day) && period.valid() && day.isAfter(period.currentEnd()))) {
            totals.warn("EXPIRED_ACTIVE_CONTRACT");
        }
        boolean active = room.getAreaActive() && room.getBuildingActive() && !room.getMaintenance();
        if (!active) {
            if (!effective.isEmpty()) {
                totals.warn("UNAVAILABLE_WITH_EFFECTIVE_LEASE");
            }
            return;
        }

        boolean invalid = periods.stream().anyMatch(period -> !period.valid() && period.assignmentStarted(day));
        boolean overlapping = effective.size() > 1;
        if (invalid) {
            totals.warn("INVALID_CONTRACT_PERIOD");
        }
        if (overlapping) {
            totals.warn("OVERLAPPING_CONTRACTS");
        }

        var moveOut = handovers.stream().filter(handover -> handover.getType() == MOVE_OUT)
                .map(HandoverRow::getTenancyId).collect(Collectors.toSet());
        boolean leaseConflict = handovers.stream().anyMatch(handover ->
                handover.getType() == MOVE_OUT && effective.contains(handover.getTenancyId())
                || handover.getType() == MOVE_IN && !moveOut.contains(handover.getTenancyId())
                    && !effective.contains(handover.getTenancyId()));
        leaseConflict |= states.stream().anyMatch(state -> state.getToStatus() == OCCUPIED && effective.isEmpty()
                || state.getToStatus() == VACANT && !effective.isEmpty());
        boolean activityConflict = states.stream().anyMatch(state -> state.getToStatus() == MAINTENANCE);
        if (leaseConflict || activityConflict) {
            totals.warn("ROOM_STATE_CONFLICT");
        }

        totals.active++;
        totals.activeUnknown |= activityConflict;
        totals.occupiedUnknown |= invalid || overlapping || leaseConflict || activityConflict && !effective.isEmpty();
        if (!effective.isEmpty()) {
            totals.occupied++;
        }
    }

    int buildingCount() {
        return buildings.size();
    }

    OccupancyAnalysis response(LocalDate day, Instant now, LocalDate from, LocalDate to,
                               List<TimePoint> series, boolean trendFailed) {
        var overall = new Totals(null, null, null);
        for (var building : buildings.values()) {
            overall.total += building.total;
            overall.active += building.active;
            overall.occupied += building.occupied;
            overall.activeUnknown |= building.activeUnknown;
            overall.occupiedUnknown |= building.occupiedUnknown;
        }
        var ranked = buildings.values().stream().sorted(OccupancyAnalysisTotals::compare)
                .map(Totals::view).toList();
        var warnings = buildings.values().stream().flatMap(building -> building.warnings.entrySet().stream()
                .map(entry -> new Warning(building.id, entry.getKey(), entry.getValue()))).toList();
        var missing = series.stream().filter(point -> point.dataStatus() == PointStatus.MISSING_DATA).count();
        var trendStatus = trendFailed ? TrendStatus.ERROR : missing == 0 ? TrendStatus.COMPLETE
                : missing == series.size() ? TrendStatus.MISSING_DATA : TrendStatus.PARTIAL;
        String message = switch (trendStatus) {
            case ERROR -> "Không thể tải xu hướng tỷ lệ lấp đầy lúc này. Vui lòng thử lại sau.";
            case MISSING_DATA -> "Chưa có đủ dữ liệu lịch sử để phân tích xu hướng tỷ lệ lấp đầy";
            default -> null;
        };
        return new OccupancyAnalysis(day, now, from, to, overall.total, overall.activeCount(), overall.occupiedCount(),
                overall.withoutLease(), overall.unavailable(), overall.rate(), overall.status(), ranked, series,
                trendStatus, message, warnings);
    }

    private static int compare(Totals left, Totals right) {
        if (left.hasRate() != right.hasRate()) {
            return left.hasRate() ? -1 : 1;
        }
        if (left.hasRate()) {
            int byRate = Long.compare((long) right.occupied * left.active, (long) left.occupied * right.active);
            if (byRate != 0) {
                return byRate;
            }
        }
        return left.id.compareTo(right.id);
    }

    static BigDecimal rate(long occupied, long active) {
        return active == 0 ? null : BigDecimal.valueOf(occupied * 100)
                .divide(BigDecimal.valueOf(active), 1, RoundingMode.HALF_UP);
    }

    private static final class Totals {
        private final UUID id;
        private final String name;
        private final String area;
        private final Map<String, Integer> warnings = new TreeMap<>();
        private int total;
        private int active;
        private int occupied;
        private boolean activeUnknown;
        private boolean occupiedUnknown;

        private Totals(UUID id, String name, String area) {
            this.id = id;
            this.name = name;
            this.area = area;
        }

        private void warn(String code) {
            warnings.merge(code, 1, Integer::sum);
        }

        private Integer activeCount() {
            return activeUnknown ? null : active;
        }

        private Integer occupiedCount() {
            return occupiedUnknown ? null : occupied;
        }

        private Integer withoutLease() {
            return activeUnknown || occupiedUnknown ? null : active - occupied;
        }

        private Integer unavailable() {
            return activeUnknown ? null : total - active;
        }

        private DataStatus status() {
            return activeUnknown || occupiedUnknown ? DataStatus.INCOMPLETE : DataStatus.COMPLETE;
        }

        private boolean hasRate() {
            return status() == DataStatus.COMPLETE && active > 0;
        }

        private BigDecimal rate() {
            return hasRate() ? OccupancyAnalysisTotals.rate(occupied, active) : null;
        }

        private Building view() {
            return new Building(id, name, area, total, activeCount(), occupiedCount(), withoutLease(), unavailable(), rate(), status());
        }
    }
}
