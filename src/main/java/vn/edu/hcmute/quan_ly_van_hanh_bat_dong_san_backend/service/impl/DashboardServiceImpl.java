package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DashboardMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.DashboardCacheConfig;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.DashboardFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardBlock;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardChartsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardChartsResponse.FinanceChartPoint;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardChartsResponse.Granularity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardChartsResponse.OccupancyChartPoint;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardFilterOptionsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardFilterOptionsResponse.AreaOption;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardFilterOptionsResponse.BuildingOption;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardSummaryResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardSummaryResponse.DebtKpi;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardSummaryResponse.DrilldownHints;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardSummaryResponse.FinanceKpi;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardSummaryResponse.NonProfitBreakdown;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardSummaryResponse.RoomStatusKpi;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DashboardCashRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DashboardCashRepository.FinanceBucketRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DashboardCashRepository.FinanceSummaryRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DashboardDebtRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DashboardScopeRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.DashboardService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostExpirySettingsService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.DashboardFilterValidator.ResolvedFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.DashboardRoomSnapshotAggregator.TimeBucket;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.DashboardFilterValidator.REPORT_ZONE;

@Service
@Slf4j
public class DashboardServiceImpl implements DashboardService {

    private static final int DAILY_THRESHOLD_DAYS = 31;
    private static final DateTimeFormatter TIME_HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM");

    private final AuthorizationService authorizationService;
    private final HostExpirySettingsService hostExpirySettingsService;
    private final DashboardFilterValidator filterValidator;
    private final DashboardScopeRepository scopeRepository;
    private final DashboardDebtRepository debtRepository;
    private final DashboardCashRepository cashRepository;
    private final DashboardRoomSnapshotAggregator roomSnapshotAggregator;
    private final TransactionTemplate readOnlyTx;
    private final CacheManager cacheManager;
    private final Clock clock;

    public DashboardServiceImpl(
            AuthorizationService authorizationService,
            HostExpirySettingsService hostExpirySettingsService,
            DashboardFilterValidator filterValidator,
            DashboardScopeRepository scopeRepository,
            DashboardDebtRepository debtRepository,
            DashboardCashRepository cashRepository,
            DashboardRoomSnapshotAggregator roomSnapshotAggregator,
            PlatformTransactionManager transactionManager,
            @Qualifier("dashboardCacheManager") CacheManager cacheManager,
            Clock clock
    ) {
        this.authorizationService = authorizationService;
        this.hostExpirySettingsService = hostExpirySettingsService;
        this.filterValidator = filterValidator;
        this.scopeRepository = scopeRepository;
        this.debtRepository = debtRepository;
        this.cashRepository = cashRepository;
        this.roomSnapshotAggregator = roomSnapshotAggregator;
        this.cacheManager = cacheManager;
        this.clock = clock;

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setReadOnly(true);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.readOnlyTx = template;
    }

    @Override
    public DashboardFilterOptionsResponse getFilterOptions(SessionIdentity identity, UUID areaId) {
        UUID hostId = requireHostId(identity);
        return readOnlyTx.execute(status -> {
            filterValidator.validateOptionalArea(hostId, areaId);
            List<AreaOption> areas = scopeRepository.findFilterAreas(hostId).stream()
                    .map(row -> new AreaOption(
                            row.getId(),
                            row.getName(),
                            row.getActive(),
                            row.getActive() ? null : DashboardMessages.INACTIVE_LABEL))
                    .toList();
            List<BuildingOption> buildings = scopeRepository.findFilterBuildings(hostId, areaId).stream()
                    .map(row -> new BuildingOption(
                            row.getId(),
                            row.getAreaId(),
                            row.getName(),
                            row.getActive(),
                            row.getActive() ? null : DashboardMessages.INACTIVE_LABEL))
                    .toList();
            return new DashboardFilterOptionsResponse(areas, buildings);
        });
    }

    @Override
    public DashboardSummaryResponse getSummary(SessionIdentity identity, DashboardFilterRequest filter, boolean refresh) {
        UUID hostId = requireHostId(identity);
        Instant now = clock.instant();
        LocalDate today = now.atZone(REPORT_ZONE).toLocalDate();

        ResolvedFilter resolved = readOnlyTx.execute(status ->
                filterValidator.validateAndResolve(hostId, filter, today));
        String cacheKey = resolved.cacheKey(hostId, today);
        Cache cache = cacheManager.getCache(DashboardCacheConfig.SUMMARY_CACHE);

        if (!refresh && cache != null) {
            DashboardSummaryResponse cached = cache.get(cacheKey, DashboardSummaryResponse.class);
            if (cached != null) {
                return cached;
            }
        }

        DashboardBlock<RoomStatusKpi> roomBlock = executeIsolatedBlock(
                "roomStatus",
                DashboardMessages.KPI_LOAD_ERROR,
                () -> {
                    int thresholdDays = hostExpirySettingsService.get(identity).expiryThresholdDays();
                    return roomSnapshotAggregator.computeRoomStatusAt(
                            hostId, resolved.areaId(), resolved.buildingId(),
                            resolved.toDate(), today, now, thresholdDays);
                }
        );

        DashboardBlock<DebtKpi> debtBlock = executeIsolatedBlock(
                "debt",
                DashboardMessages.KPI_LOAD_ERROR,
                () -> loadDebtKpi(hostId, resolved.areaId(), resolved.buildingId(), today)
        );

        DashboardBlock<FinanceKpi> financeBlock = executeIsolatedBlock(
                "finance",
                DashboardMessages.KPI_LOAD_ERROR,
                () -> loadFinanceKpi(hostId, resolved)
        );

        DashboardSummaryResponse response = new DashboardSummaryResponse(
                resolved.appliedFilter(),
                now,
                TIME_HH_MM.format(now.atZone(REPORT_ZONE)),
                roomBlock,
                debtBlock,
                financeBlock,
                buildDrilldownHints(resolved)
        );

        if (cache != null && !response.hasErrorBlock()) {
            cache.put(cacheKey, response);
        }
        return response;
    }

    @Override
    public DashboardChartsResponse getCharts(SessionIdentity identity, DashboardFilterRequest filter, boolean refresh) {
        UUID hostId = requireHostId(identity);
        Instant now = clock.instant();
        LocalDate today = now.atZone(REPORT_ZONE).toLocalDate();

        ResolvedFilter resolved = readOnlyTx.execute(status ->
                filterValidator.validateAndResolve(hostId, filter, today));
        String cacheKey = resolved.cacheKey(hostId, today);
        Cache cache = cacheManager.getCache(DashboardCacheConfig.CHARTS_CACHE);

        if (!refresh && cache != null) {
            DashboardChartsResponse cached = cache.get(cacheKey, DashboardChartsResponse.class);
            if (cached != null) {
                return cached;
            }
        }

        long inclusiveDays = ChronoUnit.DAYS.between(resolved.fromDate(), resolved.toDate()) + 1;
        Granularity granularity = inclusiveDays <= DAILY_THRESHOLD_DAYS ? Granularity.DAILY : Granularity.MONTHLY;
        List<TimeBucket> buckets = buildTimeBuckets(resolved.fromDate(), resolved.toDate(), granularity);

        DashboardBlock<List<FinanceChartPoint>> financeChartBlock = executeIsolatedBlock(
                "financeChart",
                DashboardMessages.CHART_LOAD_ERROR,
                () -> loadFinanceChart(hostId, resolved, granularity, buckets)
        );

        DashboardBlock<List<OccupancyChartPoint>> occupancyChartBlock = executeIsolatedBlock(
                "occupancyChart",
                DashboardMessages.CHART_LOAD_ERROR,
                () -> roomSnapshotAggregator.computeOccupancySeries(
                        hostId, resolved.areaId(), resolved.buildingId(), buckets, today, now)
        );

        DashboardChartsResponse response = new DashboardChartsResponse(
                resolved.appliedFilter(),
                now,
                TIME_HH_MM.format(now.atZone(REPORT_ZONE)),
                granularity,
                financeChartBlock,
                occupancyChartBlock
        );

        if (cache != null && !response.hasErrorBlock()) {
            cache.put(cacheKey, response);
        }
        return response;
    }

    private DashboardBlock<DebtKpi> loadDebtKpi(UUID hostId, UUID areaId, UUID buildingId, LocalDate today) {
        var row = debtRepository.summarizeCurrentDebt(hostId, areaId, buildingId, today);
        long unpaidCount = row == null ? 0L : row.unpaidInvoiceCount();
        BigDecimal currentDebt = row == null || row.totalCurrentDebt() == null
                ? BigDecimal.ZERO : row.totalCurrentDebt();
        long overdueCount = row == null ? 0L : row.overdueInvoiceCount();
        BigDecimal overdueDebt = row == null || row.totalOverdueDebt() == null
                ? BigDecimal.ZERO : row.totalOverdueDebt();

        DebtKpi kpi = new DebtKpi(today, unpaidCount, currentDebt, overdueCount, overdueDebt);
        List<String> notes = List.of("Công nợ được tính tại thời điểm xem, chỉ chịu ảnh hưởng của bộ lọc Khu vực/Tòa nhà.");
        return DashboardBlock.ok(kpi, unpaidCount == 0, notes);
    }

    private DashboardBlock<FinanceKpi> loadFinanceKpi(UUID hostId, ResolvedFilter resolved) {
        FinanceSummaryRow row = cashRepository.summarizeFinance(
                hostId, resolved.areaId(), resolved.buildingId(),
                resolved.startInstant(), resolved.endExclusiveInstant());

        boolean hasUnallocatedParent = resolved.buildingId() != null
                && cashRepository.hasUnallocatedParentEntries(
                hostId, resolved.areaId(), resolved.startInstant(), resolved.endExclusiveInstant());

        BigDecimal profit = row.profitIncome().subtract(row.profitExpense());
        NonProfitBreakdown nonProfit = new NonProfitBreakdown(
                row.depositIn(),
                row.depositOut(),
                row.internalTransferIn(),
                row.internalTransferOut(),
                row.otherNonProfitIn(),
                row.otherNonProfitOut()
        );

        FinanceKpi kpi = new FinanceKpi(
                row.actualIncome(),
                row.actualExpense(),
                row.profitIncome(),
                row.profitExpense(),
                profit,
                row.nonProfitIncome(),
                row.nonProfitExpense(),
                nonProfit,
                hasUnallocatedParent
        );

        List<String> notes = new ArrayList<>();
        if (row.nonProfitIncome().signum() != 0 || row.nonProfitExpense().signum() != 0) {
            notes.add("Lợi nhuận chỉ tính các khoản có ảnh hưởng lợi nhuận; không bao gồm thu/hoàn cọc và luân chuyển nội bộ.");
        }
        if (hasUnallocatedParent) {
            notes.add("Các khoản thu chi dùng chung cấp Khu vực hoặc Hệ thống không được phân bổ tự động khi lọc cấp Tòa nhà.");
        }
        return DashboardBlock.ok(kpi, row.entryCount() == 0, notes);
    }

    private DashboardBlock<List<FinanceChartPoint>> loadFinanceChart(UUID hostId, ResolvedFilter resolved,
                                                                     Granularity granularity, List<TimeBucket> buckets) {
        boolean daily = granularity == Granularity.DAILY;
        Map<LocalDate, FinanceBucketRow> byBucketStart = cashRepository
                .aggregateFinanceSeries(
                        hostId, resolved.areaId(), resolved.buildingId(),
                        resolved.startInstant(), resolved.endExclusiveInstant(), daily)
                .stream()
                .collect(Collectors.toMap(FinanceBucketRow::bucketDate, r -> r, (a, b) -> a));

        List<FinanceChartPoint> points = new ArrayList<>(buckets.size());
        boolean anyNonZero = false;
        for (TimeBucket bucket : buckets) {
            LocalDate lookupDate = daily ? bucket.startDate() : bucket.startDate().withDayOfMonth(1);
            FinanceBucketRow row = byBucketStart.get(lookupDate);
            BigDecimal income = row == null ? BigDecimal.ZERO : row.actualIncome();
            BigDecimal expense = row == null ? BigDecimal.ZERO : row.actualExpense();
            BigDecimal profit = row == null ? BigDecimal.ZERO : row.profitIncome().subtract(row.profitExpense());
            if (income.signum() != 0 || expense.signum() != 0 || profit.signum() != 0) {
                anyNonZero = true;
            }
            points.add(new FinanceChartPoint(
                    bucket.key(),
                    bucket.label(),
                    bucket.startDate(),
                    bucket.endDate(),
                    bucket.partialPeriod(),
                    income,
                    expense,
                    profit
            ));
        }
        return DashboardBlock.ok(points, !anyNonZero, List.of());
    }

    private <T> DashboardBlock<T> executeIsolatedBlock(String blockName, String errorMessage,
                                                       Supplier<DashboardBlock<T>> supplier) {
        try {
            DashboardBlock<T> result = readOnlyTx.execute(status -> supplier.get());
            return result != null ? result : DashboardBlock.error(errorMessage);
        } catch (AuthFailure authFailure) {
            throw authFailure;
        } catch (RuntimeException ex) {
            log.error("Dashboard block '{}' failed to load", blockName, ex);
            return DashboardBlock.error(errorMessage);
        }
    }

    private UUID requireHostId(SessionIdentity identity) {
        if (identity == null) {
            throw new AuthFailure(HttpStatus.UNAUTHORIZED, DashboardMessages.SESSION_INVALID);
        }
        if (identity.principal() == null
                || identity.principal().role() != AccountRole.HOST
                || identity.principal().hostId() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, DashboardMessages.FORBIDDEN);
        }
        return authorizationService.scopedQuery(identity.principal()).hostId();
    }

    static List<TimeBucket> buildTimeBuckets(LocalDate fromDate, LocalDate toDate, Granularity granularity) {
        List<TimeBucket> buckets = new ArrayList<>();
        if (granularity == Granularity.DAILY) {
            for (LocalDate day = fromDate; !day.isAfter(toDate); day = day.plusDays(1)) {
                buckets.add(new TimeBucket(
                        day.toString(),
                        DAY_MONTH.format(day),
                        day,
                        day,
                        false
                ));
            }
            return buckets;
        }

        boolean spansMultipleYears = fromDate.getYear() != toDate.getYear();
        YearMonth startMonth = YearMonth.from(fromDate);
        YearMonth endMonth = YearMonth.from(toDate);
        for (YearMonth ym = startMonth; !ym.isAfter(endMonth); ym = ym.plusMonths(1)) {
            LocalDate monthStart = ym.atDay(1);
            LocalDate monthEnd = ym.atEndOfMonth();
            LocalDate bucketStart = fromDate.isAfter(monthStart) ? fromDate : monthStart;
            LocalDate bucketEnd = toDate.isBefore(monthEnd) ? toDate : monthEnd;
            boolean partial = !bucketStart.equals(monthStart) || !bucketEnd.equals(monthEnd);

            String baseLabel = spansMultipleYears
                    ? String.format("T%02d/%d", ym.getMonthValue(), ym.getYear())
                    : String.format("T%02d", ym.getMonthValue());
            String label = partial
                    ? baseLabel + " (" + DAY_MONTH.format(bucketStart) + "–" + DAY_MONTH.format(bucketEnd) + ")"
                    : baseLabel;

            buckets.add(new TimeBucket(ym.toString(), label, bucketStart, bucketEnd, partial));
        }
        return buckets;
    }

    private static DrilldownHints buildDrilldownHints(ResolvedFilter resolved) {
        Map<String, String> scope = new LinkedHashMap<>();
        if (resolved.areaId() != null) {
            scope.put("areaId", resolved.areaId().toString());
        }
        if (resolved.buildingId() != null) {
            scope.put("buildingId", resolved.buildingId().toString());
        }

        Map<String, String> vacantRooms = new LinkedHashMap<>(scope);
        vacantRooms.put("status", "VACANT");

        Map<String, String> expiringSoonRooms = new LinkedHashMap<>(scope);
        expiringSoonRooms.put("expiringSoon", "true");

        Map<String, String> unpaidInvoices = new LinkedHashMap<>(scope);
        unpaidInvoices.put("debtOnly", "true");

        Map<String, String> overdueInvoices = new LinkedHashMap<>(scope);
        overdueInvoices.put("overdueOnly", "true");

        Map<String, String> actualIncome = new LinkedHashMap<>(scope);
        actualIncome.put("direction", "IN");
        actualIncome.put("fromDate", resolved.fromDate().toString());
        actualIncome.put("toDate", resolved.toDate().toString());

        Map<String, String> actualExpense = new LinkedHashMap<>(scope);
        actualExpense.put("direction", "OUT");
        actualExpense.put("fromDate", resolved.fromDate().toString());
        actualExpense.put("toDate", resolved.toDate().toString());

        return new DrilldownHints(
                Map.copyOf(vacantRooms),
                Map.copyOf(expiringSoonRooms),
                Map.copyOf(unpaidInvoices),
                Map.copyOf(overdueInvoices),
                Map.copyOf(actualIncome),
                Map.copyOf(actualExpense)
        );
    }
}
