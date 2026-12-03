package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProrateMode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;

public final class ProrateCalculator {
    private static final String PREVIEW_INVALID = "BILLING_PRORATE_PREVIEW_INVALID";

    private ProrateCalculator() {}

    public static long calculate(BigDecimal monthlyRent, int stayedDays, YearMonth month, ProrateMode mode) {
        if (monthlyRent == null || monthlyRent.compareTo(BigDecimal.ZERO) < 0 || month == null || mode == null) {
            throw new BadRequestException(PREVIEW_INVALID);
        }
        int daysInMonth = month.lengthOfMonth();
        if (stayedDays < 1 || stayedDays > daysInMonth) {
            throw new BadRequestException(PREVIEW_INVALID);
        }
        int divisor = mode == ProrateMode.ACTUAL_MONTH_DAYS ? daysInMonth : 30;
        return monthlyRent
                .multiply(BigDecimal.valueOf(stayedDays))
                .divide(BigDecimal.valueOf(divisor), 10, RoundingMode.HALF_UP)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
    }
}
