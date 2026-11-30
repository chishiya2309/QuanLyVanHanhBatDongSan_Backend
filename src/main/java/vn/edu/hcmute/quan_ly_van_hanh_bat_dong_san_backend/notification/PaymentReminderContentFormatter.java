package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.springframework.web.util.HtmlUtils;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

public final class PaymentReminderContentFormatter {
    private static final DateTimeFormatter PERIOD_FORMAT = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record FormattedReminder(String title, String plainBody, String htmlBody, String actionUrl) {}

    private PaymentReminderContentFormatter() {}

    public static FormattedReminder formatPaymentDue(UUID invoiceId,
                                                     String invoiceNumber,
                                                     String roomCode,
                                                     String buildingName,
                                                     String customerName,
                                                     long remainingAmount,
                                                     LocalDate dueDate,
                                                     long daysUntilDue,
                                                     String paymentReference,
                                                     String frontendOrigin) {
        String periodLabel = dueDate.format(PERIOD_FORMAT);
        String dueDateStr = dueDate.format(DATE_FORMAT);
        String roomDisplay = formatRoom(roomCode, buildingName);
        String remainingStr = formatVnd(remainingAmount);
        String actionUrl = "/invoices/customer/" + invoiceId;
        String fullUrl = normalizeOrigin(frontendOrigin) + actionUrl;
        String safeInvoiceNo = fallback(invoiceNumber, invoiceId.toString());
        String safePaymentRef = paymentReference == null ? "" : paymentReference.trim();

        String title = truncateTitle("Nhắc nhở: Hóa đơn tiền phòng kỳ " + periodLabel + " sắp đến hạn thanh toán");
        String plainBody = "Hóa đơn " + safeInvoiceNo + " cho phòng " + roomDisplay
            + " còn nợ " + remainingStr
            + ", hạn thanh toán ngày " + dueDateStr + " (còn " + daysUntilDue + " ngày)."
            + (safePaymentRef.isEmpty() ? "" : " Mã thanh toán: " + safePaymentRef + ".")
            + " Xem chi tiết và mã QR tại: " + fullUrl;

        String paymentRefHtml = safePaymentRef.isEmpty() ? ""
            : "<p><strong>Mã nhận diện thanh toán:</strong> <code>" + HtmlUtils.htmlEscape(safePaymentRef) + "</code></p>";

        String htmlBody = """
            <div style="font-family:Arial,sans-serif;line-height:1.6;color:#1f2937;max-width:600px;margin:0 auto;">
              <h2 style="color:#b45309;">%s</h2>
              <p>Xin chào %s,</p>
              <p>Hóa đơn tiền phòng kỳ <strong>%s</strong> của bạn sắp đến hạn thanh toán (còn <strong>%d ngày</strong>):</p>
              <ul>
                <li><strong>Mã hóa đơn:</strong> %s</li>
                <li><strong>Phòng:</strong> %s</li>
                <li><strong>Số tiền còn phải thanh toán:</strong> %s</li>
                <li><strong>Hạn thanh toán:</strong> %s</li>
              </ul>
              %s
              <p>Vui lòng xem chi tiết hóa đơn và quét mã QR thanh toán trực tiếp tại đường dẫn bên dưới:</p>
              <p style="margin-top:20px;">
                <a href="%s" style="background:#b45309;color:#ffffff;padding:10px 18px;text-decoration:none;border-radius:6px;display:inline-block;">Thanh toán ngay</a>
              </p>
            </div>
            """.formatted(
                HtmlUtils.htmlEscape(title),
                HtmlUtils.htmlEscape(fallback(customerName, "Quý khách")),
                HtmlUtils.htmlEscape(periodLabel),
                daysUntilDue,
                HtmlUtils.htmlEscape(safeInvoiceNo),
                HtmlUtils.htmlEscape(roomDisplay),
                HtmlUtils.htmlEscape(remainingStr),
                HtmlUtils.htmlEscape(dueDateStr),
                paymentRefHtml,
                HtmlUtils.htmlEscape(fullUrl)
            );

        return new FormattedReminder(title, plainBody, htmlBody, actionUrl);
    }

    public static FormattedReminder formatOverdue(UUID invoiceId,
                                                  String invoiceNumber,
                                                  String roomCode,
                                                  String buildingName,
                                                  String customerName,
                                                  long remainingAmount,
                                                  LocalDate dueDate,
                                                  long overdueDays,
                                                  String paymentReference,
                                                  String frontendOrigin) {
        String periodLabel = dueDate.format(PERIOD_FORMAT);
        String dueDateStr = dueDate.format(DATE_FORMAT);
        String roomDisplay = formatRoom(roomCode, buildingName);
        String remainingStr = formatVnd(remainingAmount);
        String actionUrl = "/invoices/customer/" + invoiceId;
        String fullUrl = normalizeOrigin(frontendOrigin) + actionUrl;
        String safeInvoiceNo = fallback(invoiceNumber, invoiceId.toString());
        String safePaymentRef = paymentReference == null ? "" : paymentReference.trim();

        String title = truncateTitle("CẢNH BÁO: Hóa đơn tiền phòng kỳ " + periodLabel + " đã quá hạn thanh toán!");
        String plainBody = "Hóa đơn " + safeInvoiceNo + " cho phòng " + roomDisplay
            + " đã quá hạn " + overdueDays + " ngày (hạn " + dueDateStr + ")."
            + " Số tiền nợ quá hạn: " + remainingStr + "."
            + (safePaymentRef.isEmpty() ? "" : " Mã thanh toán: " + safePaymentRef + ".")
            + " Vui lòng thanh toán ngay tại: " + fullUrl;

        String paymentRefHtml = safePaymentRef.isEmpty() ? ""
            : "<p><strong>Mã nhận diện thanh toán:</strong> <code>" + HtmlUtils.htmlEscape(safePaymentRef) + "</code></p>";

        String htmlBody = """
            <div style="font-family:Arial,sans-serif;line-height:1.6;color:#1f2937;max-width:600px;margin:0 auto;">
              <h2 style="color:#b91c1c;">%s</h2>
              <p>Xin chào %s,</p>
              <p>Hóa đơn tiền phòng kỳ <strong>%s</strong> của bạn đã <strong>quá hạn %d ngày</strong>. Vui lòng hoàn tất thanh toán ngay:</p>
              <ul>
                <li><strong>Mã hóa đơn:</strong> %s</li>
                <li><strong>Phòng:</strong> %s</li>
                <li><strong>Số tiền nợ quá hạn:</strong> %s</li>
                <li><strong>Hạn thanh toán:</strong> %s</li>
              </ul>
              %s
              <p style="margin-top:20px;">
                <a href="%s" style="background:#b91c1c;color:#ffffff;padding:10px 18px;text-decoration:none;border-radius:6px;display:inline-block;">Thanh toán ngay</a>
              </p>
            </div>
            """.formatted(
                HtmlUtils.htmlEscape(title),
                HtmlUtils.htmlEscape(fallback(customerName, "Quý khách")),
                HtmlUtils.htmlEscape(periodLabel),
                overdueDays,
                HtmlUtils.htmlEscape(safeInvoiceNo),
                HtmlUtils.htmlEscape(roomDisplay),
                HtmlUtils.htmlEscape(remainingStr),
                HtmlUtils.htmlEscape(dueDateStr),
                paymentRefHtml,
                HtmlUtils.htmlEscape(fullUrl)
            );

        return new FormattedReminder(title, plainBody, htmlBody, actionUrl);
    }

    private static String formatRoom(String roomCode, String buildingName) {
        String r = fallback(roomCode, "---");
        if (buildingName == null || buildingName.isBlank()) {
            return r;
        }
        return r + " - " + buildingName.trim();
    }

    private static String formatVnd(long amount) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"));
        return nf.format(amount) + " VND";
    }

    private static String normalizeOrigin(String origin) {
        return origin == null ? "" : origin.replaceAll("/+$", "");
    }

    private static String fallback(String value, String defaultValue) {
        return (value == null || value.isBlank()) ? defaultValue : value.trim();
    }

    private static String truncateTitle(String title) {
        return title.length() > 150 ? title.substring(0, 150) : title;
    }
}
