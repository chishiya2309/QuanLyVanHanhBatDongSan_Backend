package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExportReportRequest.Format;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExpenseBreakdownFilter.PeriodType;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record FinancialExportRequest(Type type, Format format, boolean includeTransactions, Filter filter) {
    public enum Type { CASH_FLOW, PROFIT_LOSS, EXPENSE_BREAKDOWN, COMBINED }

    public record Filter(LocalDate fromDate, LocalDate toDate, UUID areaId, UUID buildingId, UUID roomId,
                         UUID sourceId, List<String> transactionCategory, PeriodType periodType) {
        public Filter {
            transactionCategory = transactionCategory == null ? List.of() : List.copyOf(transactionCategory);
        }
    }

    public record Confirmed(FinancialExportRequest configuration, String confirmationToken) {}
}
