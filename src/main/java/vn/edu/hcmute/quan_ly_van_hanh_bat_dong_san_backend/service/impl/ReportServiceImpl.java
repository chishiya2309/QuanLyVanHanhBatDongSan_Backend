package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpenseBreakdownReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExpenseBreakdownFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfitLossFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ProfitLossReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinanceFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FinanceReport;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Isolation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ReportFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyDto;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyAnalysis.TimePoint;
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

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExpiringLeaseFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiringLeaseReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiringLeaseReport.Bucket;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiringLeaseReport.LeaseView;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.ExpiringLeaseReportRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.ExpiringLeaseReportRepository.LeaseRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostExpirySettingsService;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExportReportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ExportedReport;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverType.MOVE_IN;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverType.MOVE_OUT;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    private static final ZoneId REPORT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    static final int ROOM_BATCH_SIZE = 2000;

    private final OccupancyReportRepository repository;
    private final AreaRepository areaRepository;
    private final BuildingRepository buildingRepository;
    private final Clock clock;
    private final PlatformTransactionManager transactions;
    private final OccupancyTrendReader occupancyTrendReader;
    private final AuthorizationService authorizationService;
    private final HostExpirySettingsService expirySettings;
    private final ExpiringLeaseReportRepository expiringLeases;
    private final ReportExportWriter exportWriter;
    private final FinanceReportReader financeReader;
    private final ProfitLossReportReader profitLossReader;

    @Override
    public ExpenseBreakdownReport expenseBreakdown(SessionIdentity identity, ExpenseBreakdownFilter filter) {
        try {
            var host = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
            return profitLossReader.expenseBreakdown(host, filter);
        } catch (TransactionException | DataAccessException failure) {
            var error = new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure(
                    HttpStatus.INTERNAL_SERVER_ERROR, "EXPENSE_BREAKDOWN_UNAVAILABLE",
                    "Không thể tải báo cáo cơ cấu chi phí lúc này. Vui lòng thử lại.");
            error.initCause(failure);
            throw error;
        }
    }

    @Override
    public ProfitLossReport profitLoss(SessionIdentity identity, ProfitLossFilter filter) {
        try {
            var host = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
            return profitLossReader.report(host, filter);
        } catch (TransactionException | DataAccessException failure) {
            throw profitLossUnavailable(failure);
        }
    }

    @Override
    public ProfitLossReport.Details profitLossDetails(SessionIdentity identity, ProfitLossFilter filter,
            ProfitLossFilter.Metric metric, String categoryCode, boolean unallocated, int page, int size) {
        try {
            var host = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
            return profitLossReader.details(host, filter, metric, categoryCode, unallocated, page, size);
        } catch (TransactionException | DataAccessException failure) {
            throw profitLossUnavailable(failure);
        }
    }

    private static RuntimeException profitLossUnavailable(RuntimeException failure) {
        var error = new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure(
                HttpStatus.INTERNAL_SERVER_ERROR, "PROFIT_LOSS_REPORT_UNAVAILABLE",
                "Không thể tải báo cáo doanh thu và lời lỗ lúc này. Vui lòng thử lại sau.");
        error.initCause(failure);
        return error;
    }

    @Override
    public FinanceReport finance(
            SessionIdentity identity, FinanceFilter filter) {
        try {
            UUID host = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
            return financeReader.report(host, filter);
        } catch (org.springframework.transaction.TransactionException | org.springframework.dao.DataAccessException failure) {
            throw FinanceReportReader.unavailable(failure);
        }
    }

    @Override
    public ExportedReport exportReport(SessionIdentity identity, ExportReportRequest request) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        Instant now = clock.instant();
        LocalDate day = now.atZone(REPORT_ZONE).toLocalDate();
        var expiry = request.expiryRange();
        var trend = request.trendRange();
        if (expiry != null) {
            expiry.validate();
        }
        if (trend != null) {
            trend.validate();
            if (trend.toDate().isAfter(day)) {
                throw new BadRequestException(ExportReportRequest.INVALID_FILTER);
            }
        }
        var roomFilter = new ReportFilter(request.areaId(), request.buildingId(), 0, 20, "daysVacant,desc");
        var leaseFilter = new ExpiringLeaseFilter(request.areaId(), request.buildingId(),
                expiry == null ? null : expiry.fromDate(), expiry == null ? null : expiry.toDate(),
                0, 20, "daysRemaining,asc");
        LocalDate trendFrom = trend == null ? day.withDayOfYear(1) : trend.fromDate();
        LocalDate trendTo = trend == null ? day : trend.toDate();

        long started = System.nanoTime();
        try {
            var data = Objects.requireNonNull(reportTransaction().execute(status -> {
                var areaId = request.areaId();
                var buildingId = request.buildingId();
                var scope = validateScope(hostId, areaId, buildingId, ExportReportRequest.INVALID_FILTER);
                var current = readCurrent(hostId, roomFilter, now, day);
                var leases = readExpiring(identity, hostId, leaseFilter, day, now, true);
                long detailRows = (long) current.vacant().size() + current.buildings().size()
                        + leases.page().totalElements()
                        + current.analysis().buildingCount()
                        + ChronoUnit.MONTHS.between(YearMonth.from(trendFrom), YearMonth.from(trendTo)) + 1;
                exportWriter.checkRows(request.format(), detailRows);

                var series = occupancyTrendReader.readSnapshot(hostId, roomFilter, trendFrom, trendTo, day, now);
                var occupancy = current.analysis().response(day, now, trendFrom, trendTo, series, false);
                return new ReportExportData(scope.area(), scope.building(), current.total(), current.occupied(), current.rate(),
                        current.potential(), current.buildings(), orderedRooms(current.vacant(), roomFilter), current.warnings(), leases, occupancy);
            }));
            long renderStarted = System.nanoTime();
            byte[] bytes = exportWriter.write(request.format(), data);
            long rendered = System.nanoTime();
            String timestamp = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss").withZone(REPORT_ZONE).format(now);
            log.info("UC72 success host={} format={} area={} building={} generatedAt={} readMs={} renderMs={} bytes={}",
                    hostId, request.format(), request.areaId(), request.buildingId(), now,
                    (renderStarted - started) / 1_000_000, (rendered - renderStarted) / 1_000_000, bytes.length);
            return new ExportedReport(request.format(), "bao-cao-bat-dong-san-" + timestamp + "."
                    + request.format().extension, bytes);
        } catch (DataAccessException | TransactionException | IOException failure) {
            log.warn("UC72 failed host={} format={} generatedAt={} reason={}",
                    hostId, request.format(), now, failure.getClass().getSimpleName());
            throw new PropertyOperationException("Không thể xuất báo cáo bất động sản lúc này. Vui lòng thử lại sau.", failure);
        } catch (RuntimeException failure) {
            log.info("UC72 failed host={} format={} generatedAt={} reason={}",
                    hostId, request.format(), now, failure.getClass().getSimpleName());
            throw failure;
        }
    }

    private TransactionTemplate reportTransaction() {
        var transaction = new TransactionTemplate(transactions);
        transaction.setReadOnly(true);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        return transaction;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ExpiringLeaseReport expiringLeases(SessionIdentity identity, ExpiringLeaseFilter filter) {
        UUID hostId = HostExpirySettingsServiceImpl.hostId(identity, authorizationService);
        Instant now = clock.instant();
        LocalDate day = now.atZone(REPORT_ZONE).toLocalDate();
        try {
            validateScope(hostId, filter.areaId(), filter.buildingId());
            return readExpiring(identity, hostId, filter, day, now, false);
        } catch (DataAccessException failure) {
            throw new PropertyOperationException(
                    "Không thể tải dữ liệu phòng sắp trống lúc này. Vui lòng thử lại sau.", failure);
        }
    }

    private ExpiringLeaseReport readExpiring(SessionIdentity identity, UUID hostId, ExpiringLeaseFilter filter,
                                             LocalDate day, Instant now, boolean allRows) {
        boolean defaultRange = filter.fromDate() == null;
        LocalDate from = defaultRange ? day : filter.fromDate();
        LocalDate to = defaultRange ? day.plusDays(expirySettings.get(identity).expiryThresholdDays()) : filter.toDate();
        var applied = new ExpiringLeaseReport.AppliedFilter(filter.areaId(), filter.buildingId(), from, to,
                defaultRange, filter.sort());
        var rows = expiringLeases.leases(hostId, filter.areaId(), filter.buildingId(), day, from, to,
                defaultRange, now, !allRows);
        return summarizeExpiring(rows, filter, applied, day, now, allRows);
    }

    static ExpiringLeaseReport summarizeExpiring(List<LeaseRow> rows, ExpiringLeaseFilter filter,
                                                 ExpiringLeaseReport.AppliedFilter applied, LocalDate day, Instant now,
                                                 boolean allRows) {
        List<ExpiringLeaseReport.Warning> warnings = new ArrayList<>();
        List<LeaseView> valid = new ArrayList<>();
        var byContract = rows.stream().collect(Collectors.groupingBy(LeaseRow::getContractId, TreeMap::new,
                Collectors.toList()));
        for (var entries : byContract.values()) {
            if (entries.size() > 1) {
                entries.forEach(row -> warnings.add(leaseWarning("AMBIGUOUS_TENANCY", row)));
                continue;
            }
            LeaseRow row = entries.getFirst();
            if (row.getInvalidDates()) {
                warnings.add(leaseWarning("INVALID_CONTRACT_PERIOD", row));
            }
            if (row.getOverlapping()) {
                warnings.add(leaseWarning("OVERLAPPING_CONTRACTS", row));
            }
            if (row.getVacant()) {
                warnings.add(leaseWarning("VACANT_WITH_ACTIVE_CONTRACT", row));
            }
            if (!row.getInvalidDates() && !row.getOverlapping() && row.getEndDate() != null) {
                long remaining = ChronoUnit.DAYS.between(day, row.getEndDate());
                String handover = row.getConfirmedMoveOut() ? "Đã bàn giao – Chờ hoàn tất hợp đồng"
                        : row.getVacant() ? "Cần xác minh bàn giao" : "Chưa bàn giao";
                valid.add(new LeaseView(row.getContractId(), row.getContractNumber(), row.getRoomId(), row.getRoomCode(),
                        row.getBuildingName(), row.getCustomerName(), row.getCustomerPhone(), row.getEndDate(),
                        remaining, handover, row.getDepositRequired(), null));
            }
        }

        Comparator<LeaseView> order = Comparator.comparingLong(LeaseView::daysRemaining);
        if (filter.sort().endsWith(",desc")) {
            order = order.reversed();
        }
        valid.sort(order.thenComparing(LeaseView::contractId));
        int start = allRows ? 0 : (int) Math.min((long) filter.page() * filter.size(), valid.size());
        int end = allRows ? valid.size() : start + Math.min(filter.size(), valid.size() - start);
        var totals = valid.stream().collect(Collectors.groupingBy(item -> bucket(item.daysRemaining()), Collectors.counting()));
        var pageItems = valid.subList(start, end).stream().collect(Collectors.groupingBy(item -> bucket(item.daysRemaining())));
        var groups = Arrays.stream(Bucket.values()).map(bucket -> new ExpiringLeaseReport.Group(bucket,
                totals.getOrDefault(bucket, 0L).intValue(), pageItems.getOrDefault(bucket, List.of()))).toList();
        int overdue = totals.getOrDefault(Bucket.OVERDUE, 0L).intValue();
        int distinctRooms = (int) valid.stream().filter(item -> item.daysRemaining() >= 0).map(LeaseView::roomId)
                .distinct().count();
        return new ExpiringLeaseReport(day, now, applied,
                new ExpiringLeaseReport.Kpi(valid.size() - overdue, distinctRooms, overdue), groups,
                new ExpiringLeaseReport.Page(filter.page(), filter.size(), valid.size(),
                        Math.ceilDiv(valid.size(), filter.size())), List.copyOf(warnings));
    }

    private static ExpiringLeaseReport.Warning leaseWarning(String code, LeaseRow row) {
        return new ExpiringLeaseReport.Warning(code, row.getContractId(), row.getRoomId());
    }

    private static Bucket bucket(long remaining) {
        if (remaining < 0) {
            return Bucket.OVERDUE;
        }
        if (remaining <= 7) {
            return Bucket.DAYS_0_TO_7;
        }
        return remaining <= 30 ? Bucket.DAYS_8_TO_30 : Bucket.OVER_30;
    }

    @Override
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
        LocalDate day = now.atZone(REPORT_ZONE).toLocalDate();
        validateTrendDates(filter, day);
        LocalDate from = filter.fromDate() == null ? day.withDayOfYear(1) : filter.fromDate();
        LocalDate to = filter.toDate() == null ? day : filter.toDate();

        CurrentOccupancy current;
        try {
            current = Objects.requireNonNull(reportTransaction().execute(status -> {
                validateScope(hostId, filter.areaId(), filter.buildingId(), ReportFilter.INVALID_FILTER);
                return readCurrent(hostId, filter, now, day);
            }));
        } catch (DataAccessException | TransactionException failure) {
            throw new PropertyOperationException(
                    "Không thể tải báo cáo tỷ lệ lấp đầy lúc này. Vui lòng thử lại sau.", failure);
        }

        List<TimePoint> series;
        boolean trendFailed = false;
        try {
            series = occupancyTrendReader.read(hostId, filter, from, to, day, now);
        } catch (DataAccessException | TransactionException failure) {
            log.warn("Không thể tải xu hướng tỷ lệ lấp đầy", failure);
            series = List.of();
            trendFailed = true;
        }
        return new OccupancyDto(now, current.total(), current.occupied(), current.available(),
                current.total() - current.occupied() - current.available(),
                current.rate() == null ? null : current.rate().setScale(2, RoundingMode.HALF_UP), current.potential(),
                current.buildings(), paginate(orderedRooms(current.vacant(), filter), filter), current.warnings(),
                current.analysis().response(day, now, from, to, series, trendFailed));
    }

    private static void validateTrendDates(ReportFilter filter, LocalDate day) {
        var from = filter.fromDate();
        var to = filter.toDate();
        if (from == null && to == null) {
            return;
        }
        if (from == null || to == null || from.isAfter(to) || to.isAfter(day)
                || ChronoUnit.DAYS.between(from, to) > 366) {
            throw new BadRequestException(ReportFilter.INVALID_FILTER);
        }
    }

    private record CurrentOccupancy(int total, int occupied, int available, BigDecimal rate, BigDecimal potential,
                                    List<BuildingOccupancy> buildings, List<RoomItem> vacant, List<Warning> warnings,
                                    OccupancyAnalysisTotals analysis) {}

    private void validateScope(UUID hostId, UUID areaId, UUID buildingId) {
        validateScope(hostId, areaId, buildingId, "Bộ lọc không hợp lệ. Vui lòng chọn lại khu vực hoặc tòa nhà.");
    }

    private record ReportScope(String area, String building) {}

    private ReportScope validateScope(UUID hostId, UUID areaId, UUID buildingId, String invalidFilterMessage) {
        String areaName = "Tất cả khu vực được cấp quyền";
        String buildingName = "Tất cả tòa nhà trong phạm vi";
        if (areaId != null) {
            areaName = areaRepository.findByIdAndHostId(areaId, hostId)
                    .orElseThrow(() -> new ResourceNotFoundException("Khu vực không tồn tại hoặc không còn khả dụng."))
                    .getName();
        }
        if (buildingId != null) {
            var building = buildingRepository.findByIdAndArea_Host_Id(buildingId, hostId)
                    .orElseThrow(() -> new ResourceNotFoundException(PropertyMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN));
            if (areaId != null && !areaId.equals(building.getArea().getId())) {
                throw new BadRequestException(invalidFilterMessage);
            }
            if (areaId == null) {
                areaName = building.getArea().getName();
            }
            buildingName = building.getName();
        }
        return new ReportScope(areaName, buildingName);
    }

    private CurrentOccupancy readCurrent(UUID hostId, ReportFilter filter, Instant now, LocalDate day) {
        var rooms = repository.rooms(hostId, filter.areaId(), filter.buildingId());
        var analysis = new OccupancyAnalysisTotals(repository.buildings(hostId, filter.areaId(), filter.buildingId()));
        return summarize(hostId, rooms, now, day, analysis);
    }

    private CurrentOccupancy summarize(UUID hostId, List<RoomRow> rooms, Instant now,
                                       LocalDate day, OccupancyAnalysisTotals analysis) {
        Map<UUID, BuildingTotals> buildings = new TreeMap<>();
        Map<String, Integer> warnings = new TreeMap<>();
        List<RoomItem> vacant = new ArrayList<>();
        BigDecimal potential = BigDecimal.ZERO;
        int occupied = 0;

        for (int start = 0; start < rooms.size(); start += ROOM_BATCH_SIZE) {
            List<RoomRow> batch = rooms.subList(start, Math.min(start + ROOM_BATCH_SIZE, rooms.size()));
            List<UUID> ids = batch.stream().map(RoomRow::getRoomId).toList();
            var tenancies = repository.effectiveTenancies(ids, day, hostId).stream()
                    .collect(Collectors.groupingBy(TenancyRow::getRoomId,
                            Collectors.mapping(TenancyRow::getTenancyId, Collectors.toSet())));
            var handovers = repository.confirmedHandovers(ids, now, hostId).stream()
                    .collect(Collectors.groupingBy(HandoverRow::getRoomId));
            var states = repository.latestStates(ids, now).stream().collect(Collectors.groupingBy(StateRow::getRoomId));
            var reserved = Set.copyOf(repository.reservedRooms(ids, hostId));
            var futureStates = Set.copyOf(repository.futureStateRooms(ids, now));
            var leasePeriods = OccupancyLeasePeriods.load(repository, hostId, ids, day, now);

            for (RoomRow room : batch) {
                UUID id = room.getRoomId();
                BuildingTotals building = buildings.computeIfAbsent(room.getBuildingId(),
                        ignored -> new BuildingTotals(room.getBuildingName()));
                List<StateRow> history = states.getOrDefault(id, List.of());
                var roomHandovers = handovers.getOrDefault(id, List.of());
                analysis.add(room, day, leasePeriods.getOrDefault(id, List.of()), history, roomHandovers);
                Set<UUID> effective = tenancies.getOrDefault(id, Set.of());
                RoomStatus status = classify(room.getMaintenance(), reserved.contains(id), effective,
                        roomHandovers, history);

                if (status == null) {
                    warnings.merge("ROOM_STATE_CONFLICT", 1, Integer::sum);
                } else if (!room.getAreaActive() || !room.getBuildingActive()) {
                    continue;
                } else if (status == OCCUPIED) {
                    occupied++;
                } else if (status == VACANT && history.isEmpty()) {
                    warnings.merge("UNKNOWN_ROOM_STATUS", 1, Integer::sum);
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
                .divide(BigDecimal.valueOf(usable), java.math.MathContext.DECIMAL128);
        List<BuildingOccupancy> byBuilding = buildings.entrySet().stream()
                .map(entry -> new BuildingOccupancy(entry.getKey(), entry.getValue().name,
                        entry.getValue().vacant, entry.getValue().potential))
                .toList();
        return new CurrentOccupancy(rooms.size(), occupied, available, rate, potential, byBuilding,
                vacant,
                warnings.entrySet().stream().map(entry -> new Warning(entry.getKey(), entry.getValue())).toList(),
                analysis);
    }

    // An inferred vacancy requires corroborating state evidence before it is counted.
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

    private static List<RoomItem> orderedRooms(List<RoomItem> rooms, ReportFilter filter) {
        boolean descending = filter.sort().endsWith(",desc");
        Comparator<RoomItem> order = filter.sort().startsWith("defaultRent,")
                ? Comparator.comparing(item -> validRent(item.defaultRent()), sortOrder(descending))
                : Comparator.comparing(RoomItem::daysVacant, sortOrder(descending));
        return rooms.stream().sorted(order.thenComparing(RoomItem::roomId)).toList();
    }

    private static RoomPage paginate(List<RoomItem> rooms, ReportFilter filter) {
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
