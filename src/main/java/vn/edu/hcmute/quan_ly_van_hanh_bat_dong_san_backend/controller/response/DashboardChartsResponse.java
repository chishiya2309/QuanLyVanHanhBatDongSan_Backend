package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record DashboardChartsResponse(
        DashboardAppliedFilter appliedFilter,
        Instant refreshedAt,
        String refreshedAtDisplay,
        Granularity granularity,
        DashboardBlock<List<FinanceChartPoint>> financeChartBlock,
        DashboardBlock<List<OccupancyChartPoint>> occupancyChartBlock
) {
    public enum Granularity {
        DAILY,
        MONTHLY
    }

    public boolean hasErrorBlock() {
        return (financeChartBlock != null && financeChartBlock.isError())
                || (occupancyChartBlock != null && occupancyChartBlock.isError());
    }

    public record FinanceChartPoint(
            String key,
            String label,
            LocalDate bucketStartDate,
            LocalDate bucketEndDate,
            boolean partialPeriod,
            BigDecimal actualIncome,
            BigDecimal actualExpense,
            BigDecimal profit
    ) {}

    public record OccupancyChartPoint(
            String key,
            String label,
            LocalDate bucketStartDate,
            LocalDate bucketEndDate,
            boolean partialPeriod,
            long occupiedRooms,
            long activeRooms,
            BigDecimal occupancyRate,
            boolean insufficientHistory
    ) {}
}
