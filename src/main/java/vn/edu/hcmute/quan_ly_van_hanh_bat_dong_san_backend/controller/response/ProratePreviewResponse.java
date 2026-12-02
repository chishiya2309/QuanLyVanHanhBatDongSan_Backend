package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.math.BigDecimal;

public record ProratePreviewResponse(
        BigDecimal monthlyRent,
        int stayedDays,
        int year,
        int month,
        int daysInMonth,
        long actualMonthDaysAmount,
        long thirtyDayMonthAmount
) {
}
