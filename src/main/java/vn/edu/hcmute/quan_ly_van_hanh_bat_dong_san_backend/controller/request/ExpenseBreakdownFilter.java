package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;
import java.util.UUID;

public record ExpenseBreakdownFilter(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
        UUID areaId, UUID buildingId, UUID roomId, PeriodType periodType, Sort sort, ProfitLossFilter.Order order) {

    public enum PeriodType { MONTH, QUARTER, YEAR, CUSTOM }
    public enum Sort { GROSS_EXPENSE, NET_EXPENSE, RATIO, EXPENSE_COUNT, EXPENSE_DELTA, GROWTH_RATE }
}
