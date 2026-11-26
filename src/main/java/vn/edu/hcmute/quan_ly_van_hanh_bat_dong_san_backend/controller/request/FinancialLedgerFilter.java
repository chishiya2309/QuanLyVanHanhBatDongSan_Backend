package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;

public record FinancialLedgerFilter(Impact financialImpact, String financialCategoryCode, boolean uncategorized) {
    public enum Impact {
        OPERATING_EXPENSE, UNKNOWN, REVENUE;

        public String factKind() {
            return this == OPERATING_EXPENSE ? "EXPENSE" : name();
        }
    }

    public boolean active() {
        return financialImpact != null || financialCategoryCode != null || uncategorized;
    }

    public void validate() {
        if (active() && (financialImpact == null || (uncategorized && financialCategoryCode != null))) {
            throw new BadRequestException("Bộ lọc ảnh hưởng tài chính không hợp lệ.");
        }
    }
}
