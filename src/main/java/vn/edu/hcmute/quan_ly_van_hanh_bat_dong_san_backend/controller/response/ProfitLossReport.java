package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfitLossFilter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ProfitLossReport(
        ProfitLossFilter filter, String granularity, BigDecimal grossRevenue, BigDecimal revenueDeductions,
        BigDecimal grossExpense, BigDecimal expenseDeductions, BigDecimal revenue, BigDecimal expense,
        BigDecimal profit, BigDecimal profitMargin, Status status, BigDecimal directContribution,
        List<TimePoint> byPeriod, List<Building> byBuilding, List<Room> byRoom,
        List<ExpenseCategory> byExpenseCategory, PageWindow buildingPagination, PageWindow roomPagination,
        Totals unallocated, Unknown unknown,
        String method, boolean provisional, List<String> dataLimitations, List<String> notes, String emptyMessage) {

    public enum Status { POSITIVE, ZERO, NEGATIVE, NO_DATA }

    public record Totals(BigDecimal revenue, BigDecimal expense, BigDecimal profit, BigDecimal profitMargin) {}
    public record TimePoint(LocalDate bucket, LocalDate fromDate, LocalDate toDate, boolean partial, Totals totals) {}
    public record Building(UUID id, String name, BigDecimal directExpense, BigDecimal commonExpense, Totals totals) {}
    public record Room(UUID id, UUID buildingId, String code, BigDecimal roomRevenue, BigDecimal directExpense,
                       BigDecimal directContribution) {}
    public record ExpenseCategory(String code, String name, BigDecimal expense, BigDecimal share) {}
    public record PageWindow(int page, int size, int totalElements) {}
    public record Unknown(long count, BigDecimal totalIn, BigDecimal totalOut) {}

    public record Details(ProfitLossFilter filter, ProfitLossFilter.Metric metric, String categoryCode,
                          boolean unallocated, int page, int size, long totalElements,
                          BigDecimal totalContribution, Totals totals, String cashLedgerPath, List<Entry> entries) {}
    public record Entry(UUID cashEntryId, Instant occurredAt, String classification, String origin, String categoryCode,
                        BigDecimal amount, BigDecimal contribution, BigDecimal revenueContribution,
                        BigDecimal expenseContribution, UUID areaId, UUID buildingId, UUID roomId,
                        UUID paymentId, UUID adjustsId, String correctionKind, UUID settlementId, String reportDirection) {}
}
