package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExpenseBreakdownFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialLedgerFilter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ExpenseBreakdownReport(ExpenseBreakdownFilter filter, Period current, Period previous,
                                     BigDecimal expenseDelta, BigDecimal growthRate, List<Category> categories,
                                     Category largestExpense, Category largestIncrease, boolean ratioAvailable,
                                     boolean comparisonProvisional, boolean deductionRecognitionSupported,
                                     List<String> warnings) {

    public record Period(LocalDate fromDate, LocalDate toDate, BigDecimal totalGrossExpense,
                         BigDecimal totalExpenseDeductions, BigDecimal totalNetExpense,
                         long expenseCount, long deductionCount, boolean hasExpenseData,
                         ProfitLossReport.Unknown unknown, BigDecimal expenseWithoutProperty,
                         long expenseWithoutPropertyCount, DrillDown unknownDrillDown) {}

    public record Amounts(BigDecimal grossExpense, BigDecimal expenseDeductions, BigDecimal netExpense,
                          long expenseCount, long deductionCount) {}

    public record Category(String code, String name, Amounts current, Amounts previous,
                           BigDecimal ratio, BigDecimal expenseDelta, BigDecimal growthRate, Change change,
                           DrillDown currentDrillDown, DrillDown previousDrillDown) {}

    public record DrillDown(String path, LocalDate fromDate, LocalDate toDate,
                            java.util.UUID areaId, java.util.UUID buildingId, java.util.UUID roomId,
                            FinancialLedgerFilter.Impact financialImpact, String financialCategoryCode,
                            boolean uncategorized) {}

    public enum Change { NEW, NO_LONGER_INCURRED, INCREASED, DECREASED, UNCHANGED }
}
