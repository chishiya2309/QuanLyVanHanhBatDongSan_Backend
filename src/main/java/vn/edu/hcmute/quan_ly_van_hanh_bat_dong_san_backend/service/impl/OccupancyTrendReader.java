package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ReportFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyAnalysis.PointStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyAnalysis.TimePoint;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository.RoomRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository.StateRow;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus.MAINTENANCE;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus.OCCUPIED;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus.VACANT;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.OccupancyLeasePeriods.ZONE;

@Service
@RequiredArgsConstructor
public class OccupancyTrendReader {
    private final OccupancyReportRepository repository;

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.REPEATABLE_READ)
    public List<TimePoint> read(UUID hostId, ReportFilter filter, LocalDate from, LocalDate to,
                                LocalDate asOfDate, Instant now) {
        return readSnapshot(hostId, filter, from, to, asOfDate, now);
    }

    List<TimePoint> readSnapshot(UUID hostId, ReportFilter filter, LocalDate from, LocalDate to,
                                 LocalDate asOfDate, Instant now) {
        var months = new TreeMap<YearMonth, RoomDays>();
        for (var day = from; !day.isAfter(to); day = day.plusDays(1)) {
            var cutoff = day.plusDays(1).atStartOfDay(ZONE).toInstant().minusNanos(1);
            months.computeIfAbsent(YearMonth.from(day), ignored -> new RoomDays())
                    .days.add(new Cutoff(day, cutoff.isAfter(now) ? now : cutoff));
        }

        // Property hierarchy and ownership are fixed by the supported property lifecycle.
        // Use recorded activity and room states as evidence at each historical cutoff.
        var rooms = repository.rooms(hostId, filter.areaId(), filter.buildingId());
        Map<UUID, NavigableMap<Instant, Boolean>> activity = new HashMap<>();
        for (var row : repository.activity(hostId, filter.areaId(), filter.buildingId(), now)) {
            var events = activity.computeIfAbsent(row.getPropertyId(), ignored -> new TreeMap<>());
            if (events.containsKey(row.getChangedAt())
                    && !Boolean.valueOf(row.getActive()).equals(events.get(row.getChangedAt()))) {
                events.put(row.getChangedAt(), null);
            } else {
                events.put(row.getChangedAt(), row.getActive());
            }
        }

        for (int start = 0; start < rooms.size(); start += ReportServiceImpl.ROOM_BATCH_SIZE) {
            var batch = rooms.subList(start, Math.min(start + ReportServiceImpl.ROOM_BATCH_SIZE, rooms.size()));
            var ids = batch.stream().map(RoomRow::getRoomId).toList();
            var states = repository.stateHistory(ids, now).stream().collect(Collectors.groupingBy(StateRow::getRoomId));
            var leases = OccupancyLeasePeriods.load(repository, hostId, ids, to, now);
            for (var room : batch) {
                var timeline = roomTimeline(states.getOrDefault(room.getRoomId(), List.of()));
                var periods = leases.getOrDefault(room.getRoomId(), List.of());
                for (var month : months.values()) {
                    if (!month.missing) {
                        accumulate(month, room, activity, timeline, periods);
                    }
                }
            }
        }
        return months.entrySet().stream().map(entry -> {
            var month = entry.getKey();
            var days = entry.getValue();
            var status = days.missing ? PointStatus.MISSING_DATA
                    : days.active == 0 ? PointStatus.NO_ACTIVE_ROOM_DAYS : PointStatus.COMPLETE;
            return new TimePoint(month.toString(), days.missing ? null : OccupancyAnalysisTotals.rate(days.occupied, days.active),
                    status, month.equals(YearMonth.from(asOfDate)));
        }).toList();
    }

    private static NavigableMap<Instant, RoomStatus> roomTimeline(List<StateRow> events) {
        NavigableMap<Instant, RoomStatus> states = new TreeMap<>();
        RoomStatus previous = null;
        for (var event : events) {
            var changedAt = event.getChangedAt();
            if (states.containsKey(changedAt)) {
                states.put(changedAt, null);
            } else {
                if (previous != null && previous != event.getFromStatus()) {
                    states.put(states.lastKey(), null);
                }
                states.put(changedAt, event.getToStatus());
            }
            previous = event.getToStatus();
        }
        return states;
    }

    private static void accumulate(RoomDays result, RoomRow room, Map<UUID, NavigableMap<Instant, Boolean>> activity,
                                   NavigableMap<Instant, RoomStatus> states, List<OccupancyLeasePeriods.Period> periods) {
        var areaEvents = activity.get(room.getAreaId());
        var buildingEvents = activity.get(room.getBuildingId());
        for (var entry : result.days) {
            var day = entry.day();
            var cutoff = entry.instant();
            if (room.getCreatedAt().isAfter(cutoff)) {
                continue;
            }
            var areaActive = at(areaEvents, cutoff);
            var buildingActive = at(buildingEvents, cutoff);
            var state = at(states, cutoff);
            if (Boolean.FALSE.equals(areaActive) || Boolean.FALSE.equals(buildingActive) || state == MAINTENANCE) {
                continue;
            }
            if (areaActive == null || buildingActive == null || state == null) {
                result.missing = true;
                return;
            }
            int occupied = 0;
            for (var period : periods) {
                if (!period.valid() && period.assignmentStarted(day)) {
                    result.missing = true;
                    return;
                }
                if (period.historical(day, cutoff)) {
                    occupied++;
                }
            }
            if (occupied > 1 || occupied == 0 && state == OCCUPIED || occupied > 0 && state == VACANT) {
                result.missing = true;
                return;
            }
            result.active++;
            result.occupied += occupied;
        }
    }

    private static <T> T at(NavigableMap<Instant, T> events, Instant cutoff) {
        var event = events == null ? null : events.floorEntry(cutoff);
        return event == null ? null : event.getValue();
    }

    private record Cutoff(LocalDate day, Instant instant) {}

    private static final class RoomDays {
        final List<Cutoff> days = new ArrayList<>();
        long occupied;
        long active;
        boolean missing;
    }
}
