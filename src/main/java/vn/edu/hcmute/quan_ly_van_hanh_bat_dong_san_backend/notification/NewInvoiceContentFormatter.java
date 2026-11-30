package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.springframework.web.util.HtmlUtils;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger.DeliveryPayload;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

public final class NewInvoiceContentFormatter {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter PERIOD_FORMAT = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record FormattedContent(String title, String plainBody, String htmlBody, String actionUrl) {}

    private NewInvoiceContentFormatter() {}

    public static FormattedContent format(DeliveryPayload payload, String frontendOrigin) {
        Map<String, Object> data = payload.invoiceData() == null ? Map.of() : payload.invoiceData();
        String invoiceNumber = stringVal(data.get("invoiceNumber"), payload.invoiceId().toString());
        String roomCode = stringVal(data.get("roomCode"), "---");
        String buildingName = stringVal(data.get("buildingName"), "");
        String paymentRef = stringVal(data.get("paymentReference"), "");
        long total = longVal(data.get("total"), 0L);
        long remaining = longVal(data.get("remaining"), total);
        boolean zeroAmount = Boolean.TRUE.equals(data.get("zeroAmount")) || total == 0L;
        String dueDateRaw = stringVal(data.get("dueDate"), "");
        String dueDateFormatted = formatDate(dueDateRaw);
        String periodLabel = resolvePeriodLabel(dueDateRaw);

        String actionUrl = "/invoices/customer/" + payload.invoiceId();
        String fullUrl = (frontendOrigin == null ? "" : frontendOrigin.replaceAll("/+$", "")) + actionUrl;
        String totalFormatted = formatVnd(total);
        String remainingFormatted = formatVnd(remaining);
        String roomDisplay = buildingName.isBlank() ? roomCode : roomCode + " - " + buildingName;

        String title;
        String plainBody;
        String htmlBody;

        if (zeroAmount) {
            title = "Hóa đơn tiền phòng kỳ " + periodLabel + " đã được tất toán (0 VND)";
            plainBody = "Hóa đơn " + invoiceNumber + " cho phòng " + roomDisplay
                + " có tổng tiền 0 VND và đã được tất toán tự động. Bạn không phát sinh công nợ cần thanh toán trong kỳ này."
                + " Xem chi tiết: " + fullUrl;
            htmlBody = """
                <div style="font-family:Arial,sans-serif;line-height:1.6;color:#1f2937;max-width:600px;margin:0 auto;">
                  <h2 style="color:#0f766e;">%s</h2>
                  <p>Xin chào %s,</p>
                  <p>Hóa đơn tiền phòng <strong>%s</strong> cho phòng <strong>%s</strong> đã được phát hành với tổng số tiền <strong>0 VND</strong> và đã được tất toán. Bạn không phát sinh công nợ cần thanh toán trong kỳ này.</p>
                  <p style="margin-top:20px;">
                    <a href="%s" style="background:#0f766e;color:#ffffff;padding:10px 18px;text-decoration:none;border-radius:6px;display:inline-block;">Xem chi tiết hóa đơn</a>
                  </p>
                </div>
                """.formatted(
                    HtmlUtils.htmlEscape(title),
                    HtmlUtils.htmlEscape(stringVal(payload.customerName(), "Quý khách")),
                    HtmlUtils.htmlEscape(invoiceNumber),
                    HtmlUtils.htmlEscape(roomDisplay),
                    HtmlUtils.htmlEscape(fullUrl)
                );
        } else {
            title = "Hóa đơn tiền phòng kỳ " + periodLabel + " đã được phát hành";
            plainBody = "Hóa đơn " + invoiceNumber + " cho phòng " + roomDisplay
                + " đã được phát hành. Tổng tiền: " + totalFormatted
                + (remaining != total ? " (Còn lại: " + remainingFormatted + ")" : "")
                + ". Hạn thanh toán: " + dueDateFormatted
                + (paymentRef.isBlank() ? "" : ". Mã thanh toán: " + paymentRef)
                + ". Xem chi tiết: " + fullUrl;
            String paymentInfoHtml = paymentRef.isBlank() ? "" :
                "<p><strong>Mã nhận diện thanh toán (Nội dung chuyển khoản):</strong> <code>"
                    + HtmlUtils.htmlEscape(paymentRef) + "</code></p>";
            htmlBody = """
                <div style="font-family:Arial,sans-serif;line-height:1.6;color:#1f2937;max-width:600px;margin:0 auto;">
                  <h2 style="color:#1d4ed8;">%s</h2>
                  <p>Xin chào %s,</p>
                  <p>Hóa đơn tiền phòng kỳ <strong>%s</strong> đã được phát hành với thông tin chi tiết:</p>
                  <ul>
                    <li><strong>Mã hóa đơn:</strong> %s</li>
                    <li><strong>Phòng:</strong> %s</li>
                    <li><strong>Tổng tiền phải thanh toán:</strong> %s</li>
                    <li><strong>Hạn thanh toán:</strong> %s</li>
                  </ul>
                  %s
                  <p>Bạn có thể xem chi tiết hóa đơn điện tử và mã QR thanh toán trực tiếp tại đường dẫn bên dưới:</p>
                  <p style="margin-top:20px;">
                    <a href="%s" style="background:#1d4ed8;color:#ffffff;padding:10px 18px;text-decoration:none;border-radius:6px;display:inline-block;">Thanh toán ngay / Xem hóa đơn</a>
                  </p>
                </div>
                """.formatted(
                    HtmlUtils.htmlEscape(title),
                    HtmlUtils.htmlEscape(stringVal(payload.customerName(), "Quý khách")),
                    HtmlUtils.htmlEscape(periodLabel),
                    HtmlUtils.htmlEscape(invoiceNumber),
                    HtmlUtils.htmlEscape(roomDisplay),
                    HtmlUtils.htmlEscape(totalFormatted),
                    HtmlUtils.htmlEscape(dueDateFormatted),
                    paymentInfoHtml,
                    HtmlUtils.htmlEscape(fullUrl)
                );
        }

        if (title.length() > 150) {
            title = title.substring(0, 150);
        }
        return new FormattedContent(title, plainBody, htmlBody, actionUrl);
    }

    private static String resolvePeriodLabel(String dueDateRaw) {
        try {
            if (!dueDateRaw.isBlank()) {
                return LocalDate.parse(dueDateRaw).format(PERIOD_FORMAT);
            }
        } catch (Exception ignored) {
            // Fallback to current VN month
        }
        return LocalDate.now(VN_ZONE).format(PERIOD_FORMAT);
    }

    private static String formatDate(String raw) {
        try {
            if (!raw.isBlank()) {
                return LocalDate.parse(raw).format(DATE_FORMAT);
            }
        } catch (Exception ignored) {
            // Return raw fallback
        }
        return raw.isBlank() ? "---" : raw;
    }

    private static String formatVnd(long amount) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"));
        return nf.format(amount) + " VND";
    }

    private static String stringVal(Object value, String fallback) {
        if (value == null) return fallback;
        String text = value.toString().trim();
        return text.isEmpty() ? fallback : text;
    }

    private static long longVal(Object value, long fallback) {
        if (value instanceof Number n) return n.longValue();
        if (value != null) {
            try {
                return Long.parseLong(value.toString().trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
