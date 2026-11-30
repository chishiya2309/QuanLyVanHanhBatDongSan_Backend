package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;

public final class ManualNotificationSanitizer {
    private static final Document.OutputSettings OUTPUT_SETTINGS = new Document.OutputSettings().prettyPrint(false);

    private ManualNotificationSanitizer() {}

    public static String sanitizeTitle(String rawTitle) {
        if (rawTitle == null) {
            return "";
        }
        String cleaned = Jsoup.clean(rawTitle, "", Safelist.none(), OUTPUT_SETTINGS).trim();
        return cleaned.length() > 255 ? cleaned.substring(0, 255) : cleaned;
    }

    public static String sanitizeBody(String rawBody) {
        if (rawBody == null) {
            return "";
        }
        String normalizedLineBreaks = rawBody
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\n", "<br/>");
        return Jsoup.clean(normalizedLineBreaks, "", Safelist.basic(), OUTPUT_SETTINGS).trim();
    }
}
