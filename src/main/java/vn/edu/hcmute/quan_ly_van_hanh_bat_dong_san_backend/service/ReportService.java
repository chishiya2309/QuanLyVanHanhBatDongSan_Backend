package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpenseBreakdownReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExpenseBreakdownFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfitLossFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ProfitLossReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinanceFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FinanceReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExpiringLeaseFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ReportFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiringLeaseReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyDto;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExportReportRequest;

public interface ReportService {

    ExpenseBreakdownReport expenseBreakdown(SessionIdentity identity, ExpenseBreakdownFilter filter);

    ProfitLossReport profitLoss(SessionIdentity identity, ProfitLossFilter filter);

    ProfitLossReport.Details profitLossDetails(SessionIdentity identity, ProfitLossFilter filter,
            ProfitLossFilter.Metric metric, String categoryCode, boolean unallocated, int page, int size);

    FinanceReport finance(
            SessionIdentity identity, FinanceFilter filter);

    ExportedReport exportReport(SessionIdentity identity, ExportReportRequest request);

    ExpiringLeaseReport expiringLeases(SessionIdentity identity, ExpiringLeaseFilter filter);

    OccupancyDto occupancy(SessionIdentity identity, ReportFilter filter);
}
