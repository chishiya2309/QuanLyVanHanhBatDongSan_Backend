package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpenseBreakdownReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FinanceReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ProfitLossReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface FinancialExportService {
    Preview preview(SessionIdentity identity, FinancialExportRequest request);
    Result export(SessionIdentity identity, FinancialExportRequest.Confirmed request);

    record Scope(FinancialExportRequest.Filter filter, LocalDate comparisonFrom, LocalDate comparisonTo) {}
    record Preview(Scope scope, List<String> changes, String confirmationToken) {}
    record Snapshot(Scope scope, Instant capturedAt, String dataPolicy, FinanceReport cashFlow,
                    ProfitLossReport profitLoss, ExpenseBreakdownReport expenseBreakdown) {}
    record Result(Snapshot snapshot, ExportedReport file) {}
}
