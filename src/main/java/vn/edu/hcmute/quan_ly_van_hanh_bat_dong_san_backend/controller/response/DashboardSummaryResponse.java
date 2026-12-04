package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

public record DashboardSummaryResponse(
        DashboardAppliedFilter appliedFilter,
        Instant refreshedAt,
        String refreshedAtDisplay,
        DashboardBlock<RoomStatusKpi> roomStatusBlock,
        DashboardBlock<DebtKpi> debtBlock,
        DashboardBlock<FinanceKpi> financeBlock,
        DrilldownHints drilldownHints
) {
    public boolean hasErrorBlock() {
        return (roomStatusBlock != null && roomStatusBlock.isError())
                || (debtBlock != null && debtBlock.isError())
                || (financeBlock != null && financeBlock.isError());
    }

    public record RoomStatusKpi(
            LocalDate asOfDate,
            long totalActiveRooms,
            long occupiedRooms,
            long vacantRooms,
            long reservedRooms,
            long maintenanceRooms,
            long expiringSoonRooms,
            int expiryThresholdDays
    ) {}

    public record DebtKpi(
            LocalDate asOfDate,
            long unpaidInvoiceCount,
            BigDecimal totalCurrentDebt,
            long overdueInvoiceCount,
            BigDecimal totalOverdueDebt
    ) {}

    public record FinanceKpi(
            BigDecimal actualIncome,
            BigDecimal actualExpense,
            BigDecimal profitIncome,
            BigDecimal profitExpense,
            BigDecimal profit,
            BigDecimal nonProfitIncome,
            BigDecimal nonProfitExpense,
            NonProfitBreakdown nonProfitBreakdown,
            boolean hasUnallocatedParentEntries
    ) {}

    public record NonProfitBreakdown(
            BigDecimal depositIn,
            BigDecimal depositOut,
            BigDecimal internalTransferIn,
            BigDecimal internalTransferOut,
            BigDecimal otherNonProfitIn,
            BigDecimal otherNonProfitOut
    ) {}

    public record DrilldownHints(
            Map<String, String> vacantRooms,
            Map<String, String> expiringSoonRooms,
            Map<String, String> unpaidInvoices,
            Map<String, String> overdueInvoices,
            Map<String, String> actualIncome,
            Map<String, String> actualExpense
    ) {}
}
