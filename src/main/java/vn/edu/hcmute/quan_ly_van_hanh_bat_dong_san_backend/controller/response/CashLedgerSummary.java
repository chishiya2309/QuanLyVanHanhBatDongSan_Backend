package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.math.BigDecimal;

public record CashLedgerSummary(
        BigDecimal totalIncome,
        BigDecimal totalExpense,
        BigDecimal netCashFlow,
        BigDecimal estimatedProfit
) {
    public static CashLedgerSummary zero() {
        return new CashLedgerSummary(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }
}
