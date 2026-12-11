package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

import java.util.Locale;
import java.util.regex.Pattern;

public final class LoginIdentifierNormalizer {
    private static final Pattern PHONE_CHARS = Pattern.compile("^[+0-9\\s().-]+$");
    private static final Pattern VN_MOBILE = Pattern.compile("^0[35789]\\d{8}$");

    private LoginIdentifierNormalizer() {}

    public static String normalizeForLookup(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String phoneCandidate = tryNormalizeVietnamesePhone(trimmed);
        if (phoneCandidate != null) {
            return phoneCandidate;
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    public static String tryNormalizeVietnamesePhone(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || !PHONE_CHARS.matcher(trimmed).matches()) {
            return null;
        }
        String compact = trimmed.replaceAll("[\\s().-]", "");
        if (compact.startsWith("+84")) {
            compact = "0" + compact.substring(3);
        } else if (compact.startsWith("0084")) {
            compact = "0" + compact.substring(4);
        } else if (compact.startsWith("84") && compact.length() == 11) {
            compact = "0" + compact.substring(2);
        }
        return VN_MOBILE.matcher(compact).matches() ? compact : null;
    }

    public static boolean isValidVietnamesePhone(String raw) {
        return tryNormalizeVietnamesePhone(raw) != null;
    }
}
