package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DashboardMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.DashboardCacheConfig;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.DashboardFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardBlock;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardChartsResponse.Granularity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardSummaryResponse.RoomStatusKpi;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiryThresholdResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ScopedQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AreaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BuildingRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DashboardCashRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DashboardCashRepository.FinanceBucketRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DashboardCashRepository.FinanceSummaryRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DashboardDebtRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DashboardDebtRepository.DebtSummaryRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DashboardScopeRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostExpirySettingsService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DashboardServiceImplTest {

    @Mock private AuthorizationService authorizationService;
    @Mock private HostExpirySettingsService hostExpirySettingsService;
    @Mock private AreaRepository areaRepository;
    @Mock private BuildingRepository buildingRepository;
    @Mock private DashboardScopeRepository scopeRepository;
    @Mock private DashboardDebtRepository debtRepository;
    @Mock private DashboardCashRepository cashRepository;
    @Mock private DashboardRoomSnapshotAggregator roomSnapshotAggregator;
    @Mock private PlatformTransactionManager transactionManager;

    private CacheManager cacheManager;
    private MutableTestClock clock;
    private DashboardServiceImpl service;

    private UUID hostId;
    private SessionIdentity hostIdentity;

    @BeforeEach
    void setUp() {
        hostId = UUID.randomUUID();
        hostIdentity = hostIdentityFor(hostId, AccountRole.HOST);
        clock = new MutableTestClock(Instant.parse("2026-05-15T03:30:00Z")); // 10:30 UTC+7
        cacheManager = new DashboardCacheConfig().dashboardCacheManager();

        lenient().when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());
        lenient().when(authorizationService.scopedQuery(any(Principal.class)))
                .thenAnswer(inv -> {
                    Principal p = inv.getArgument(0);
                    return new ScopedQuery(p.hostId(), p.customerId(), null, 0, 20);
                });

        var validator = new DashboardFilterValidator(areaRepository, buildingRepository);
        service = new DashboardServiceImpl(
                authorizationService,
                hostExpirySettingsService,
                validator,
                scopeRepository,
                debtRepository,
                cashRepository,
                roomSnapshotAggregator,
                transactionManager,
                cacheManager,
                clock
        );
    }

    @Test
    void rejectsUnauthenticatedAndNonHostUsers() {
        var unauth = assertThrows(AuthFailure.class, () -> service.getSummary(null, null, false));
        assertEquals(HttpStatus.UNAUTHORIZED, unauth.getStatus());
        assertEquals(DashboardMessages.SESSION_INVALID, unauth.getMessage());

        var customerIdentity = hostIdentityFor(UUID.randomUUID(), AccountRole.CUSTOMER);
        var forbidden = assertThrows(AuthFailure.class, () -> service.getSummary(customerIdentity, null, false));
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatus());
        assertEquals(DashboardMessages.FORBIDDEN, forbidden.getMessage());
    }

    @Test
    void isolatesErrorBlockAndDoesNotCacheResponseWithErrors() {
        when(hostExpirySettingsService.get(hostIdentity))
                .thenReturn(new ExpiryThresholdResponse(30, ExpiryThresholdResponse.Source.HOST_OVERRIDE));
        when(roomSnapshotAggregator.computeRoomStatusAt(eq(hostId), any(), any(), any(), any(), any(), eq(30)))
                .thenReturn(DashboardBlock.ok(new RoomStatusKpi(LocalDate.of(2026, 5, 15), 10, 7, 1, 1, 1, 2, 30), false, List.of()));
        when(debtRepository.summarizeCurrentDebt(eq(hostId), any(), any(), any()))
                .thenThrow(new DataAccessResourceFailureException("DB down"));
        when(cashRepository.summarizeFinance(eq(hostId), any(), any(), any(), any()))
                .thenReturn(zeroFinance());

        var first = service.getSummary(hostIdentity, null, false);
        assertEquals(DashboardBlock.Status.OK, first.roomStatusBlock().status());
        assertEquals(DashboardBlock.Status.ERROR, first.debtBlock().status());
        assertNull(first.debtBlock().data());
        assertEquals(DashboardMessages.KPI_LOAD_ERROR, first.debtBlock().errorMessage());
        assertEquals(DashboardBlock.Status.OK, first.financeBlock().status());
        assertTrue(first.hasErrorBlock());

        // Second call must hit repositories again because error response was NOT cached
        service.getSummary(hostIdentity, null, false);
        verify(debtRepository, times(2)).summarizeCurrentDebt(eq(hostId), any(), any(), any());
    }

    @Test
    void cachesHealthySummaryAndBypassesCacheOnForceRefresh() {
        when(hostExpirySettingsService.get(hostIdentity))
                .thenReturn(new ExpiryThresholdResponse(30, ExpiryThresholdResponse.Source.HOST_OVERRIDE));
        when(roomSnapshotAggregator.computeRoomStatusAt(eq(hostId), any(), any(), any(), any(), any(), eq(30)))
                .thenReturn(DashboardBlock.ok(new RoomStatusKpi(LocalDate.of(2026, 5, 15), 5, 4, 1, 0, 0, 1, 30), false, List.of()));
        when(debtRepository.summarizeCurrentDebt(eq(hostId), any(), any(), any()))
                .thenReturn(debtRow(2, "5000000", 1, "2000000"));
        when(cashRepository.summarizeFinance(eq(hostId), any(), any(), any(), any()))
                .thenReturn(new FinanceSummaryRow(
                        3, bd("12000000"), bd("4000000"), bd("10000000"), bd("3000000"),
                        bd("2000000"), bd("1000000"), bd("2000000"), bd("0"),
                        bd("0"), bd("1000000"), bd("0"), bd("0")));

        var first = service.getSummary(hostIdentity, null, false);
        assertEquals("10:30", first.refreshedAtDisplay());
        assertEquals(bd("7000000"), first.financeBlock().data().profit());

        // Advance clock by 20 seconds -> cache hit keeps original refreshedAt
        clock.advanceSeconds(20);
        var cached = service.getSummary(hostIdentity, null, false);
        assertEquals(first.refreshedAt(), cached.refreshedAt());
        verify(debtRepository, times(1)).summarizeCurrentDebt(eq(hostId), any(), any(), any());

        // Force refresh -> bypasses cache and updates refreshedAt
        clock.advanceSeconds(60);
        var refreshed = service.getSummary(hostIdentity, null, true);
        assertNotEquals(first.refreshedAt(), refreshed.refreshedAt());
        assertEquals("10:31", refreshed.refreshedAtDisplay());
        verify(debtRepository, times(2)).summarizeCurrentDebt(eq(hostId), any(), any(), any());
    }

    @Test
    void choosesDailyFor31DaysAndMonthlyWithPartialLabelsOver31Days() {
        when(cashRepository.aggregateFinanceSeries(eq(hostId), any(), any(), any(), any(), eq(true)))
                .thenReturn(List.of(new FinanceBucketRow(LocalDate.of(2026, 4, 15), bd("1000"), bd("400"), bd("1000"), bd("400"))));
        when(roomSnapshotAggregator.computeOccupancySeries(eq(hostId), any(), any(), any(), any(), any()))
                .thenReturn(DashboardBlock.ok(List.of(), true, List.of()));

        // Exactly 31 inclusive days: 2026-04-15 to 2026-05-15 -> DAILY
        var daily = service.getCharts(hostIdentity,
                new DashboardFilterRequest(null, "2026-04-15", "2026-05-15", null, null), false);
        assertEquals(Granularity.DAILY, daily.granularity());
        assertEquals(31, daily.financeChartBlock().data().size());

        // 32+ days: 2026-01-20 to 2026-03-10 -> MONTHLY with partial labels
        when(cashRepository.aggregateFinanceSeries(eq(hostId), any(), any(), any(), any(), eq(false)))
                .thenReturn(List.of());
        var monthly = service.getCharts(hostIdentity,
                new DashboardFilterRequest(null, "2026-01-20", "2026-03-10", null, null), false);
        assertEquals(Granularity.MONTHLY, monthly.granularity());
        var points = monthly.financeChartBlock().data();
        assertEquals(3, points.size());
        assertEquals("T01 (20/01–31/01)", points.get(0).label());
        assertTrue(points.get(0).partialPeriod());
        assertEquals("T02", points.get(1).label());
        assertFalse(points.get(1).partialPeriod());
        assertEquals("T03 (01/03–10/03)", points.get(2).label());
        assertTrue(points.get(2).partialPeriod());
    }

    @Test
    void computesOccupancyRateIncludingReservedAndMaintenanceInDenominator() {
        assertEquals(bd("0.00"), DashboardRoomSnapshotAggregator.occupancyRate(0, 0));
        assertEquals(bd("50.00"), DashboardRoomSnapshotAggregator.occupancyRate(2, 4));
        assertEquals(bd("66.67"), DashboardRoomSnapshotAggregator.occupancyRate(2, 3));
    }

    private static SessionIdentity hostIdentityFor(UUID hostId, AccountRole role) {
        return new SessionIdentity(
                UUID.randomUUID(),
                new Principal(UUID.randomUUID(), role, role == AccountRole.HOST ? hostId : null,
                        role == AccountRole.CUSTOMER ? UUID.randomUUID() : null),
                "host@example.com"
        );
    }

    private static FinanceSummaryRow zeroFinance() {
        return new FinanceSummaryRow(0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    private static DebtSummaryRow debtRow(long unpaid, String current, long overdue, String overdueDebt) {
        return new DebtSummaryRow(unpaid, bd(current), overdue, bd(overdueDebt));
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    private static final class MutableTestClock extends Clock {
        private Instant current;

        MutableTestClock(Instant initial) {
            this.current = initial;
        }

        void advanceSeconds(long seconds) {
            this.current = this.current.plusSeconds(seconds);
        }

        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return current; }
    }
}
