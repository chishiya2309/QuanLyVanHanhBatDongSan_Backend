package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ReportFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyDto;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyDto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PropertyOperationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AreaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BuildingRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ReportService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverType.MOVE_IN;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverType.MOVE_OUT;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus.*;

@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    private static final ZoneId REPORT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int ROOM_BATCH_SIZE = 2000;

    private final OccupancyReportRepository repository;
    private final AreaRepository areaRepository;
    private final BuildingRepository buildingRepository;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public OccupancyDto occupancy(SessionIdentity identity, ReportFilter filter) {
        if (identity == null) {
            throw new AuthFailure(HttpStatus.UNAUTHORIZED, PropertyMessages.SESSION_INVALID);
        }
        if (identity.principal() == null || identity.principal().role() != AccountRole.HOST
                || identity.principal().hostId() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, PropertyMessages.FORBIDDEN);
        }

        UUID hostId = identity.principal().hostId();
        Instant now = clock.instant();
        try {
            validateScope(hostId, filter);
            List<RoomRow> rooms = repository.rooms(hostId, filter.areaId(), filter.buildingId());
            return summarize(rooms, filter, now);
        } catch (DataAccessException failure) {
            throw new PropertyOperationException(
                    "Không thể tải dữ liệu báo cáo phòng trống lúc này. Vui lòng thử lại sau.", failure);
        }
    }

    private void validateScope(UUID hostId, ReportFilter filter) {
        if (filter.areaId() != null && areaRepository.findByIdAndHostId(filter.areaId(), hostId).isEmpty()) {
            throw new ResourceNotFoundException("Khu vực không tồn tại hoặc không còn khả dụng.");
        }
        if (filter.buildingId() != null) {
            var building = buildingRepository.findByIdAndArea_Host_Id(filter.buildingId(), hostId)
                    .orElseThrow(() -> new ResourceNotFoundException(PropertyMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN));
            if (filter.areaId() != null && !filter.areaId().equals(building.getArea().getId())) {
                throw new BadRequestException("Bộ lọc không hợp lệ. Vui lòng chọn lại khu vực hoặc tòa nhà.");
            }
        }
    }

    private OccupancyDto summarize(List<RoomRow> rooms, ReportFilter filter, Instant now) {
        LocalDate day = now.atZone(REPORT_ZONE).toLocalDate();
        Map<UUID, BuildingTotals> buildings = new TreeMap<>();
        Map<String, Integer> warnings = new TreeMap<>();
        List<RoomItem> vacant = new ArrayList<>();
        BigDecimal potential = BigDecimal.ZERO;
        int occupied = 0;

        for (int start = 0; start < rooms.size(); start += ROOM_BATCH_SIZE) {
            List<RoomRow> batch = rooms.subList(start, Math.min(start + ROOM_BATCH_SIZE, rooms.size()));
            List<UUID> ids = batch.stream().map(RoomRow::getRoomId).toList();
            var tenancies = repository.effectiveTenancies(ids, day).stream()
                    .collect(Collectors.groupingBy(TenancyRow::getRoomId,
                            Collectors.mapping(TenancyRow::getTenancyId, Collectors.toSet())));
            var handovers = repository.confirmedHandovers(ids, now).stream()
                    .collect(Collectors.groupingBy(HandoverRow::getRoomId));
            var states = repository.latestStates(ids, now).stream().collect(Collectors.groupingBy(StateRow::getRoomId));
            var reserved = Set.copyOf(repository.reservedRooms(ids));
            var futureStates = Set.copyOf(repository.futureStateRooms(ids, now));

            for (RoomRow room : batch) {
                UUID id = room.getRoomId();
                BuildingTotals building = buildings.computeIfAbsent(room.getBuildingId(),
                        ignored -> new BuildingTotals(room.getBuildingName()));
                List<StateRow> history = states.getOrDefault(id, List.of());
                Set<UUID> effective = tenancies.getOrDefault(id, Set.of());
                RoomStatus status = classify(room.getMaintenance(), reserved.contains(id), effective,
                        handovers.getOrDefault(id, List.of()), history);

                if (status == null) {
                    warnings.merge("ROOM_STATE_CONFLICT", 1, Integer::sum);
                } else if (!room.getAreaActive() || !room.getBuildingActive()) {
                    continue;
                } else if (status == OCCUPIED) {
                    occupied++;
                } else if (status == VACANT) {
                    BigDecimal rent = validRent(room.getDefaultRent());
                    building.vacant++;
                    if (rent == null) {
                        warnings.merge("INVALID_DEFAULT_RENT", 1, Integer::sum);
                    } else {
                        potential = potential.add(rent);
                        building.potential = building.potential.add(rent);
                    }
                    Long days = daysVacant(history, futureStates.contains(id), day);
                    if (days == null) {
                        warnings.merge("UNKNOWN_VACANT_SINCE", 1, Integer::sum);
                    }
                    vacant.add(new RoomItem(id, room.getCode(), room.getName(), room.getBuildingId(),
                            room.getBuildingName(), room.getAreaId(), room.getAreaName(), room.getArea(),
                            room.getDefaultRent(), days));
                }
            }
        }

        int available = vacant.size();
        int usable = occupied + available;
        BigDecimal rate = usable == 0 ? null : BigDecimal.valueOf(100L * available)
                .divide(BigDecimal.valueOf(usable), 2, RoundingMode.HALF_UP);
        List<BuildingOccupancy> byBuilding = buildings.entrySet().stream()
                .map(entry -> new BuildingOccupancy(entry.getKey(), entry.getValue().name,
                        entry.getValue().vacant, entry.getValue().potential))
                .toList();
        return new OccupancyDto(now, rooms.size(), occupied, available, rooms.size() - usable,
                rate, potential, byBuilding, paginate(vacant, filter),
                warnings.entrySet().stream().map(entry -> new Warning(entry.getKey(), entry.getValue())).toList());
    }

    // Room has no persisted status. Infer it for legacy rooms without a state record.
    // A null result represents conflicting evidence and keeps the room unavailable.
    private static RoomStatus classify(boolean maintenance, boolean reserved, Set<UUID> effective,
                                       List<HandoverRow> handovers, List<StateRow> states) {
        Set<UUID> movedOut = handovers.stream().filter(row -> row.getType() == MOVE_OUT)
                .map(HandoverRow::getTenancyId).collect(Collectors.toSet());
        boolean pendingOtherHandover = handovers.stream().anyMatch(row -> row.getType() == MOVE_IN
                && !movedOut.contains(row.getTenancyId()) && !effective.contains(row.getTenancyId()));
        boolean leased = !effective.isEmpty();
        RoomStatus inferred = maintenance ? MAINTENANCE : leased ? OCCUPIED : reserved ? RESERVED : VACANT;
        boolean stateMismatch = states.stream().anyMatch(state -> state.getToStatus() != inferred
                && !(maintenance && state.getToStatus() == VACANT));

        if (stateMismatch || effective.size() > 1 || !Collections.disjoint(effective, movedOut)
                || pendingOtherHandover || leased && (maintenance || reserved)) {
            return null;
        }
        return inferred;
    }

    private static BigDecimal validRent(BigDecimal rent) {
        return rent != null && rent.signum() > 0 ? rent : null;
    }

    private static Long daysVacant(List<StateRow> states, boolean hasFutureState, LocalDate day) {
        if (hasFutureState || states.size() != 1 || states.getFirst().getFromStatus() == VACANT) {
            return null;
        }
        return ChronoUnit.DAYS.between(states.getFirst().getChangedAt().atZone(REPORT_ZONE).toLocalDate(), day);
    }

    private static RoomPage paginate(List<RoomItem> rooms, ReportFilter filter) {
        boolean descending = filter.sort().endsWith(",desc");
        Comparator<RoomItem> order = filter.sort().startsWith("defaultRent,")
                ? Comparator.comparing(item -> validRent(item.defaultRent()), sortOrder(descending))
                : Comparator.comparing(RoomItem::daysVacant, sortOrder(descending));
        rooms.sort(order.thenComparing(RoomItem::roomId));

        int total = rooms.size();
        int start = (int) Math.min((long) filter.page() * filter.size(), total);
        int end = start + Math.min(filter.size(), total - start);
        return new RoomPage(List.copyOf(rooms.subList(start, end)), filter.page(), filter.size(), total,
                Math.ceilDiv(total, filter.size()));
    }

    private static <T extends Comparable<? super T>> Comparator<T> sortOrder(boolean descending) {
        Comparator<T> order = descending ? Comparator.reverseOrder() : Comparator.naturalOrder();
        return Comparator.nullsLast(order);
    }

    private static final class BuildingTotals {
        private final String name;
        private int vacant;
        private BigDecimal potential = BigDecimal.ZERO;

        private BuildingTotals(String name) {
            this.name = name;
        }
    }
}
