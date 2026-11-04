package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

import java.util.regex.Pattern;

public final class PhoneNumbers {
    private static final String INTERNATIONAL_DIGITS = "\\+[1-9][0-9]{1,14}";
    private static final String VIETNAMESE_MOBILE_DIGITS = "0[35789][0-9]{8}";
    public static final String INPUT_PATTERN = "^(?:" + VIETNAMESE_MOBILE_DIGITS + "|" + INTERNATIONAL_DIGITS + ")$";
    private static final Pattern INTERNATIONAL = Pattern.compile("^" + INTERNATIONAL_DIGITS + "$");
    private static final Pattern VIETNAMESE_MOBILE = Pattern.compile("^" + VIETNAMESE_MOBILE_DIGITS + "$");

    private PhoneNumbers() {}

    public static String normalize(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return VIETNAMESE_MOBILE.matcher(trimmed).matches() ? "+84" + trimmed.substring(1) : trimmed;
    }

    public static boolean isValid(String value) {
        return value != null && INTERNATIONAL.matcher(value).matches();
    }
}
