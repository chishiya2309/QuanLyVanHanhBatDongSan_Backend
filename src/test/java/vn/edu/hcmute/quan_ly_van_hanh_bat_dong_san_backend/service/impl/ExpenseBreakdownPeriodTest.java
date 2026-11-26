package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.ProfitLossRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.ProfitLossRepository.ExpenseGroup;
import org.junit.jupiter.api.Test;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExpenseBreakdownFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExpenseBreakdownFilter.PeriodType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExpenseBreakdownPeriodTest {
    @Test
    void defaultsToMonthToDateAndUsesImmediateWindowWhenPreviousMonthIsShorter() {
        var filter = ProfitLossReportReader.expenseFilter(request(null, null, null), LocalDate.parse("2025-03-30"));
        assertEquals(LocalDate.parse("2025-03-01"), filter.fromDate());
        assertEquals(LocalDate.parse("2025-03-30"), filter.toDate());
        assertPeriod(filter, "2025-01-30", "2025-02-28");
    }

    @Test
    void matchesCompleteCalendarPeriodsEvenWhenTheirLengthsDiffer() {
        var today = LocalDate.parse("2025-10-15");
        assertPeriod(ProfitLossReportReader.expenseFilter(request("2025-03-01", "2025-03-31", PeriodType.MONTH), today),
                "2025-02-01", "2025-02-28");
        assertPeriod(ProfitLossReportReader.expenseFilter(request("2025-07-01", "2025-09-30", PeriodType.QUARTER), today),
                "2025-04-01", "2025-06-30");
        assertPeriod(ProfitLossReportReader.expenseFilter(request(null, null, PeriodType.YEAR), today),
                "2024-01-01", "2024-10-14");
    }

    @Test
    void preservesExplicitCustomDatesAndRejectsInvalidFilters() {
        var today = LocalDate.parse("2025-10-15");
        var filter = ProfitLossReportReader.expenseFilter(request("2025-10-02", "2025-10-04", null), today);
        assertEquals(PeriodType.CUSTOM, filter.periodType());
        assertPeriod(filter, "2025-09-29", "2025-10-01");
        assertThrows(BadRequestException.class, () -> ProfitLossReportReader.expenseFilter(
                request("2025-10-02", "2025-10-04", PeriodType.MONTH), today));
        assertThrows(BadRequestException.class, () -> ProfitLossReportReader.expenseFilter(
                request("2025-10-01", "2025-10-16", null), today));
        assertThrows(BadRequestException.class, () -> ProfitLossReportReader.expenseFilter(
                request("2025-10-02", "2025-10-01", null), today));
        assertThrows(BadRequestException.class, () -> ProfitLossReportReader.expenseFilter(
                request("2025-10-02", null, null), today));
    }

    @Test
    void zeroNetWithActivityKeepsSignedGroupsAndSuppressesInvalidRatios() {
        var ledger = mock(CashLedgerRepository.class);
        var repository = mock(ProfitLossRepository.class);
        var clock = Clock.fixed(Instant.parse("2025-03-10T17:00:00Z"), ZoneOffset.UTC);
        when(repository.expenseGroups(any(), any(), any(), any()))
                .thenReturn(List.of(expenseGroup("MAINTENANCE", 10), expenseGroup(null, -10)),
                        List.of(expenseGroup("MAINTENANCE", 20), expenseGroup(null, -10)));
        var report = new ProfitLossReportReader(repository, ledger, clock)
                .expenseBreakdown(UUID.randomUUID(), request(null, null, null));

        assertTrue(report.current().hasExpenseData());
        assertEquals(BigDecimal.ZERO, report.current().totalNetExpense());
        assertEquals(new BigDecimal("-100.00"), report.growthRate());
        assertFalse(report.ratioAvailable());
        assertNull(report.largestIncrease());
        var uncategorized = report.categories().getLast();
        assertEquals(BigDecimal.TEN.negate(), uncategorized.current().netExpense());
        assertNull(uncategorized.growthRate());
        assertNull(uncategorized.ratio());
        assertTrue(uncategorized.currentDrillDown().uncategorized());
        assertEquals(LocalDate.parse("2025-03-11"), report.current().toDate());
    }

    private static ExpenseGroup expenseGroup(String code, long amount) {
        return new ExpenseGroup(code, code, BigDecimal.valueOf(amount), 1, 0,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0);
    }

    private static ExpenseBreakdownFilter request(String from, String to, PeriodType type) {
        return new ExpenseBreakdownFilter(from == null ? null : LocalDate.parse(from),
                to == null ? null : LocalDate.parse(to), null, null, null, type, null, null);
    }

    private static void assertPeriod(ExpenseBreakdownFilter filter, String from, String to) {
        var previous = ProfitLossReportReader.comparisonPeriod(filter);
        assertEquals(LocalDate.parse(from), previous.from());
        assertEquals(LocalDate.parse(to), previous.to());
    }
}
