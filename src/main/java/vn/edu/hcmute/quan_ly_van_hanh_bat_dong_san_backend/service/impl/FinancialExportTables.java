package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpenseBreakdownReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FinanceReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ProfitLossReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.ReportExportWriter.Money;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.ReportExportWriter.Percent;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.ReportExportWriter.Table;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class FinancialExportTables {
    private static final String DISCLAIMER = "Báo cáo được tổng hợp từ các giao dịch tài chính đã được ghi nhận trong hệ thống, phục vụ mục đích quản trị nội bộ và phân tích hoạt động kinh doanh. Báo cáo không thay thế báo cáo tài chính, hồ sơ kế toán hoặc chứng từ thuế theo quy định pháp luật";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    private FinancialExportTables() {}

    static byte[] render(ReportExportWriter writer, FinancialExportRequest config, UUID host,
                         FinancialExportServiceImpl.Data data) throws IOException {
        String title = switch (config.type()) {
            case CASH_FLOW -> "Báo cáo thu chi và dòng tiền";
            case PROFIT_LOSS -> "Báo cáo doanh thu, chi phí và lời lỗ";
            case EXPENSE_BREAKDOWN -> "Báo cáo cơ cấu chi phí";
            case COMBINED -> "Báo cáo tài chính tổng hợp";
        };
        var snapshot = data.snapshot();
        var scope = snapshot.scope();
        var filter = scope.filter();
        var tables = new ArrayList<Table>();
        var overview = new Table("Tổng quan", "Thông tin", "Giá trị");
        var notes = new Table("Ghi chú", "Nội dung", "Diễn giải");
        tables.add(overview);
        overview.add("Báo cáo", title);
        overview.add("Cơ sở kinh doanh", data.labels().businessName());
        overview.add("Mã Host", host);
        overview.add("Kỳ báo cáo", DATE.format(filter.fromDate()) + " – " + DATE.format(filter.toDate()));
        if (scope.comparisonFrom() != null) {
            overview.add("Kỳ đối chiếu", DATE.format(scope.comparisonFrom()) + " – " + DATE.format(scope.comparisonTo()));
        }
        overview.add("Khu vực", scopeValue(filter.areaId(), data.labels().area()));
        overview.add("Tòa nhà", scopeValue(filter.buildingId(), data.labels().building()));
        overview.add("Phòng", scopeValue(filter.roomId(), data.labels().room()));
        if (snapshot.cashFlow() != null) overview.add("Nguồn tiền", scopeValue(filter.sourceId(), data.labels().source()));
        if (!filter.transactionCategory().isEmpty()) {
            overview.add("Danh mục giao dịch", String.join(", ", filter.transactionCategory()));
        }
        overview.add("Đơn vị tiền tệ", "VNĐ");
        overview.add("Thời điểm kết xuất", snapshot.capturedAt().atZone(FinancialExportServiceImpl.ZONE).toString());
        notes.add("Mục đích", DISCLAIMER);
        notes.add("Dữ liệu", "Sử dụng dữ liệu mới nhất trong phạm vi đã xác nhận tại thời điểm xuất.");
        if (data.empty()) notes.add("Kỳ báo cáo", "Không có giao dịch tài chính phát sinh trong kỳ báo cáo đã chọn");
        if (snapshot.cashFlow() != null) cashFlow(tables, notes, snapshot.cashFlow());
        if (snapshot.profitLoss() != null) profitLoss(tables, notes, snapshot.profitLoss());
        if (snapshot.expenseBreakdown() != null) expense(tables, notes, snapshot.expenseBreakdown());
        tables.add(notes);
        writer.checkRows(config.format(), tables.stream().mapToLong(table -> table.rows().size()).sum());
        if (config.includeTransactions()) {
            var details = new Table("Giao dịch cấu thành", "Mã giao dịch", "Ngày hiệu lực", "Kỳ", "Loại",
                    "Danh mục", "Số tiền gốc", "Số tiền ghi nhận", "Nguồn tiền", "Khu vực", "Tòa nhà", "Phòng",
                    "Diễn giải", "Khoản mục báo cáo", "Tham chiếu thanh toán", "Tham chiếu điều chỉnh",
                    "Tham chiếu tất toán", "Tham chiếu tiền cọc", "Tham chiếu điều chuyển");
            for (var row : data.transactions()) {
                var e = row.entry();
                details.add(e.id().toString(), e.occurredAt().atZone(FinancialExportServiceImpl.ZONE).toLocalDate(),
                        row.period(), e.origin() + " / " + e.reportDirection(), e.category(), money(BigDecimal.valueOf(e.amount())),
                        money(BigDecimal.valueOf(e.reportAmount())), e.sourceId(), e.areaId(), e.buildingId(), e.roomId(),
                        e.note(), String.join("; ", row.roles()), e.paymentId(), e.adjustsId(), e.settlementId(),
                        e.depositId(), e.transferId());
            }
            tables.add(details);
        }
        return writer.write(config.format(), title, tables, true);
    }

    private static void cashFlow(List<Table> tables, Table notes, FinanceReport report) {
        var totals = new Table("Dòng tiền", "Chỉ số", "VNĐ");
        totals.add("Tổng Thu", money(report.totalIn()));
        totals.add("Tổng Chi", money(report.totalOut()));
        totals.add("Dòng tiền ròng", money(report.cashFlow()));
        totals.add("Điều chuyển vào", money(report.transferIn()));
        totals.add("Điều chuyển ra", money(report.transferOut()));
        tables.add(totals);
        var trend = new Table("Xu hướng dòng tiền", "Mốc", "Tổng thu", "Tổng chi", "Dòng tiền ròng",
                "Điều chuyển vào", "Điều chuyển ra");
        var points = "DAY".equals(report.granularity()) ? report.byDay() : report.byMonth();
        points.forEach(p -> trend.add(p.at(), money(p.totalIn()), money(p.totalOut()), money(p.cashFlow()),
                money(p.transferIn()), money(p.transferOut())));
        tables.add(trend);
        cashGroups(tables, "Nguồn tiền", report.bySource());
        cashGroups(tables, "Dòng tiền theo khu vực", report.byArea());
        cashGroups(tables, "Dòng tiền theo tòa nhà", report.byBuilding());
        cashGroups(tables, "Dòng tiền theo phòng", report.byRoom());
        cashGroups(tables, "Danh mục dòng tiền", report.byCategory());
        cashGroups(tables, "Thành phần dòng tiền", report.composition());
        notes.add("UC73", "Dòng tiền ròng là chênh lệch giữa Tổng Thu và Tổng Chi theo chính sách ghi nhận UC73.");
        if (report.emptyMessage() != null) notes.add("UC73", report.emptyMessage());
    }

    private static void cashGroups(List<Table> tables, String name, List<FinanceReport.Group> groups) {
        if (groups.isEmpty()) return;
        var table = new Table(name, "Nhóm", "Tổng thu", "Tổng chi", "Dòng tiền ròng",
                "Điều chuyển vào", "Điều chuyển ra");
        groups.forEach(g -> table.add(g.label(), money(g.totalIn()), money(g.totalOut()), money(g.cashFlow()),
                money(g.transferIn()), money(g.transferOut())));
        tables.add(table);
    }

    private static void profitLoss(List<Table> tables, Table notes, ProfitLossReport report) {
        var totals = new Table("Lời lỗ", "Chỉ số", "Giá trị");
        totals.add("Doanh thu gộp", money(report.grossRevenue()));
        totals.add("Giảm trừ doanh thu", money(report.revenueDeductions()));
        totals.add("Doanh thu", money(report.revenue()));
        totals.add("Chi phí gộp", money(report.grossExpense()));
        totals.add("Giảm trừ chi phí", money(report.expenseDeductions()));
        totals.add("Chi phí", money(report.expense()));
        totals.add("Lợi nhuận quản trị", money(report.profit()));
        totals.add("Tỷ suất lợi nhuận", percent(report.profitMargin()));
        totals.add("Đóng góp trực tiếp", money(report.directContribution()));
        totals.add("Doanh thu chưa xác định bất động sản", money(report.unallocated().revenue()));
        totals.add("Chi phí chưa xác định bất động sản", money(report.unallocated().expense()));
        totals.add("Số giao dịch chưa xác định bản chất", report.unknown().count());
        totals.add("Giá trị thu chưa xác định", money(report.unknown().totalIn()));
        totals.add("Giá trị chi chưa xác định", money(report.unknown().totalOut()));
        tables.add(totals);
        var trend = new Table("Xu hướng lời lỗ", "Mốc", "Từ ngày", "Đến ngày", "Doanh thu", "Chi phí", "Lợi nhuận", "Tỷ suất");
        report.byPeriod().forEach(p -> trend.add(p.bucket(), p.fromDate(), p.toDate(), money(p.totals().revenue()),
                money(p.totals().expense()), money(p.totals().profit()), percent(p.totals().profitMargin())));
        tables.add(trend);
        var buildings = new Table("Lời lỗ theo tòa nhà", "Tòa nhà", "Doanh thu", "Chi phí trực tiếp",
                "Chi phí chung", "Tổng chi phí", "Lợi nhuận", "Tỷ suất");
        report.byBuilding().forEach(b -> buildings.add(b.name(), money(b.totals().revenue()), money(b.directExpense()),
                money(b.commonExpense()), money(b.totals().expense()), money(b.totals().profit()), percent(b.totals().profitMargin())));
        tables.add(buildings);
        var rooms = new Table("Đóng góp theo phòng", "Phòng", "Mã tòa nhà", "Doanh thu", "Chi phí trực tiếp", "Đóng góp trực tiếp");
        report.byRoom().forEach(r -> rooms.add(r.code(), r.buildingId(), money(r.roomRevenue()), money(r.directExpense()),
                money(r.directContribution())));
        tables.add(rooms);
        var categories = new Table("Nhóm chi phí lời lỗ", "Danh mục", "Chi phí", "Tỷ trọng");
        report.byExpenseCategory().forEach(c -> categories.add(c.name(), money(c.expense()), percent(c.share())));
        tables.add(categories);
        notes.add("UC74", report.method());
        notes.add("UC74", "Lợi nhuận quản trị là chênh lệch giữa doanh thu và chi phí được ghi nhận theo UC74.");
        report.dataLimitations().forEach(n -> notes.add("Giới hạn UC74", n));
        report.notes().forEach(n -> notes.add("UC74", n));
        if (report.emptyMessage() != null) notes.add("UC74", report.emptyMessage());
    }

    private static void expense(List<Table> tables, Table notes, ExpenseBreakdownReport report) {
        var totals = new Table("Tổng hợp chi phí", "Chỉ số", "Kỳ báo cáo", "Kỳ đối chiếu");
        var c = report.current();
        var p = report.previous();
        totals.add("Tổng chi phí gộp", money(c.totalGrossExpense()), money(p.totalGrossExpense()));
        totals.add("Giảm trừ chi phí", money(c.totalExpenseDeductions()), money(p.totalExpenseDeductions()));
        totals.add("Tổng chi phí ròng", money(c.totalNetExpense()), money(p.totalNetExpense()));
        totals.add("Số giao dịch chi phí", c.expenseCount(), p.expenseCount());
        totals.add("Chi phí chưa xác định phạm vi", money(c.expenseWithoutProperty()), money(p.expenseWithoutProperty()));
        totals.add("Số giao dịch chưa xác định bản chất", c.unknown().count(), p.unknown().count());
        totals.add("Giá trị thu chưa xác định", money(c.unknown().totalIn()), money(p.unknown().totalIn()));
        totals.add("Giá trị chi chưa xác định", money(c.unknown().totalOut()), money(p.unknown().totalOut()));
        totals.add("Biến động chi phí", money(report.expenseDelta()), null);
        totals.add("Tốc độ biến động", percent(report.growthRate()), null);
        totals.add("Nhóm chi phí lớn nhất", report.largestExpense() == null ? null : report.largestExpense().name(), null);
        totals.add("Nhóm tăng nhiều nhất", report.largestIncrease() == null ? null : report.largestIncrease().name(), null);
        tables.add(totals);
        var categories = new Table("Cơ cấu chi phí", "Danh mục", "Số giao dịch", "Chi phí gộp", "Giảm trừ",
                "Chi phí ròng", "Tỷ trọng", "Số giao dịch kỳ trước", "Chi phí kỳ trước", "Biến động", "Tốc độ biến động");
        report.categories().forEach(g -> categories.add(g.name(), g.current().expenseCount(),
                money(g.current().grossExpense()), money(g.current().expenseDeductions()), money(g.current().netExpense()),
                percent(g.ratio()), g.previous().expenseCount(), money(g.previous().netExpense()), money(g.expenseDelta()),
                percent(g.growthRate())));
        tables.add(categories);
        notes.add("UC75", "Tỷ trọng nhóm tính trên tổng chi phí gộp theo quy tắc UC75.");
        report.warnings().forEach(n -> notes.add("Cảnh báo UC75", n));
    }

    private static Object scopeValue(UUID id, String label) {
        if (label != null) return label;
        return id == null ? "Tất cả trong phạm vi quản lý" : id;
    }
    private static Money money(BigDecimal value) { return value == null ? null : new Money(value); }
    private static Percent percent(BigDecimal value) { return value == null ? null : new Percent(value); }
}
