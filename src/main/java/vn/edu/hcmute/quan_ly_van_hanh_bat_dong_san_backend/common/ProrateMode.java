package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

import java.util.Locale;

public enum ProrateMode {
    ACTUAL_MONTH_DAYS,
    THIRTY_DAY_MONTH;

    public static ProrateMode fromValue(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ProrateMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
