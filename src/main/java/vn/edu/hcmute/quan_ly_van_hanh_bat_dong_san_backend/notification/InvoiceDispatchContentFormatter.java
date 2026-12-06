package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.springframework.web.util.HtmlUtils;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class InvoiceDispatchContentFormatter {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter PERIOD_FORMAT = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record FormattedDispatchContent(
        String title,
        String plainBody,
        String htmlBody,
        String actionUrl,
        String qrPngBase64
    ) {}

    private InvoiceDispatchContentFormatter() {}

    public static String buildDefaultTitle(String invoiceNumber, LocalDate dueDate, boolean paidResend) {
        String periodLabel = dueDate != null
            ? dueDate.format(PERIOD_FORMAT)
            : LocalDate.now(VN_ZONE).format(PERIOD_FORMAT);
        String label = invoiceNumber != null && !invoiceNumber.isBlank() ? invoiceNumber : periodLabel;
        if (paidResend) {
            return "[ĐÃ THANH TOÁN ĐẦY ĐỦ] Đối chiếu hóa đơn " + label + " kỳ " + periodLabel;
        }
        return "Thông báo hóa đơn " + label + " kỳ " + periodLabel;
    }

    public static FormattedDispatchContent format(UUID invoiceId,
                                                  String customerName,
                                                  Map<String, Object> data,
                                                  String customMessage,
                                                  boolean paidResend,
                                                  PaymentQRService.Transfer transfer,
                                                  String frontendOrigin,
                                                  String publicPaymentUrl) {
        Map<String, Object> safeData = data == null ? Map.of() : data;
        String invoiceNumber = stringVal(safeData.get("invoiceNumber"), invoiceId.toString());
        String roomCode = stringVal(safeData.get("roomCode"), "---");
        String buildingName = stringVal(safeData.get("buildingName"), "");
        String paymentRef = stringVal(safeData.get("paymentReference"), "");
        long total = longVal(safeData.get("total"), 0L);
        long paidAmount = longVal(safeData.get("paidAmount"), 0L);
        long remaining = longVal(safeData.get("remaining"), Math.max(0L, total - paidAmount));
        String dueDateRaw = stringVal(safeData.get("dueDate"), "");
        String periodFromRaw = stringVal(safeData.get("billingPeriodFrom"), "");
        String periodToRaw = stringVal(safeData.get("billingPeriodTo"), "");

        boolean isPaidFull = paidResend || remaining <= 0L || total <= 0L;
        String dueDateFormatted = formatDate(dueDateRaw);
        String periodDisplay = formatPeriod(periodFromRaw, periodToRaw, dueDateRaw);
        String roomDisplay = buildingName.isBlank() ? roomCode : roomCode + " - " + buildingName;

        String actionUrl = "/invoices/customer/" + invoiceId;
        String baseOrigin = frontendOrigin == null ? "" : frontendOrigin.replaceAll("/+$", "");
        String onlineUrl = (publicPaymentUrl != null && !publicPaymentUrl.isBlank())
            ? publicPaymentUrl
            : baseOrigin + actionUrl;

        String totalFormatted = formatVnd(total);
        String paidFormatted = formatVnd(paidAmount);
        String remainingFormatted = formatVnd(remaining);
        String recipientName = stringVal(customerName, "Quý khách");
        String safeCustomMessage = customMessage == null ? "" : customMessage.trim();

        String title = buildDefaultTitle(invoiceNumber, parseDateOrNull(dueDateRaw), isPaidFull);
        if (title.length() > 250) {
            title = title.substring(0, 250);
        }

        String lineItemsHtml = renderLinesHtml(safeData.get("lines"));
        String customMessageHtml = safeCustomMessage.isBlank() ? "" : """
            <div style="margin:16px 0;padding:12px 14px;background:#f8fafc;border-left:4px solid #0284c7;border-radius:4px;">
              <strong>Lời nhắn từ chủ nhà:</strong><br/>
              <span>%s</span>
            </div>
            """.formatted(HtmlUtils.htmlEscape(safeCustomMessage).replace("\n", "<br/>"));

        if (isPaidFull) {
            String plainBody = "[ĐÃ THANH TOÁN ĐẦY ĐỦ] Hóa đơn " + invoiceNumber
                + " cho phòng " + roomDisplay
                + " (kỳ " + periodDisplay + ")"
                + " có tổng tiền " + totalFormatted
                + ", đã thanh toán " + paidFormatted
                + ", dư nợ 0 VND. Hóa đơn đã thanh toán đầy đủ, gửi lại để bạn đối chiếu."
                + (safeCustomMessage.isBlank() ? "" : " Lời nhắn: " + safeCustomMessage)
                + " Xem chi tiết: " + onlineUrl;

            String htmlBody = """
                <div style="font-family:Arial,sans-serif;line-height:1.6;color:#1f2937;max-width:640px;margin:0 auto;">
                  <div style="display:inline-block;padding:4px 10px;background:#dcfce7;color:#166534;font-weight:bold;border-radius:4px;font-size:12px;margin-bottom:8px;">
                    ĐÃ THANH TOÁN ĐẦY ĐỦ
                  </div>
                  <h2 style="color:#0f766e;margin-top:4px;">%s</h2>
                  <p>Xin chào <strong>%s</strong>,</p>
                  <p>Chủ nhà gửi lại thông tin hóa đơn <strong>%s</strong> (phòng <strong>%s</strong>, kỳ <strong>%s</strong>) để bạn đối chiếu. Hóa đơn này <strong>đã thanh toán đầy đủ</strong>, không phát sinh dư nợ.</p>
                  <ul>
                    <li><strong>Tổng tiền hóa đơn:</strong> %s</li>
                    <li><strong>Số tiền đã thanh toán:</strong> %s</li>
                    <li><strong>Số tiền còn nợ:</strong> 0 VND</li>
                  </ul>
                  %s
                  %s
                  <p style="margin-top:20px;">
                    <a href="%s" style="background:#0f766e;color:#ffffff;padding:10px 18px;text-decoration:none;border-radius:6px;display:inline-block;">Xem chi tiết hóa đơn</a>
                  </p>
                </div>
                """.formatted(
                HtmlUtils.htmlEscape(title),
                HtmlUtils.htmlEscape(recipientName),
                HtmlUtils.htmlEscape(invoiceNumber),
                HtmlUtils.htmlEscape(roomDisplay),
                HtmlUtils.htmlEscape(periodDisplay),
                HtmlUtils.htmlEscape(totalFormatted),
                HtmlUtils.htmlEscape(paidFormatted),
                lineItemsHtml,
                customMessageHtml,
                HtmlUtils.htmlEscape(onlineUrl)
            );
            return new FormattedDispatchContent(title, plainBody, htmlBody, actionUrl, null);
        }

        boolean qrReady = transfer != null
            && "READY".equals(transfer.status())
            && transfer.png() != null
            && !transfer.png().isBlank();
        String qrPngBase64 = qrReady ? transfer.png() : null;

        String bankName = transfer != null ? stringVal(transfer.bankName(), "") : "";
        String accountNo = transfer != null ? stringVal(transfer.accountNumber(), "") : "";
        String accountHolder = transfer != null ? stringVal(transfer.accountHolder(), "") : "";
        String effectiveRef = transfer != null && transfer.reference() != null && !transfer.reference().isBlank()
            ? transfer.reference()
            : paymentRef;

        StringBuilder transferHtml = new StringBuilder();
        if (!bankName.isBlank() || !accountNo.isBlank() || !effectiveRef.isBlank()) {
            transferHtml.append("<div style=\"margin:16px 0;padding:12px 14px;background:#eff6ff;border:1px solid #bfdbfe;border-radius:6px;\">");
            transferHtml.append("<p style=\"margin:0 0 8px 0;\"><strong>Thông tin chuyển khoản thanh toán:</strong></p><ul style=\"margin:0;padding-left:18px;\">");
            if (!bankName.isBlank()) {
                transferHtml.append("<li><strong>Ngân hàng:</strong> ").append(HtmlUtils.htmlEscape(bankName)).append("</li>");
            }
            if (!accountNo.isBlank()) {
                transferHtml.append("<li><strong>Số tài khoản:</strong> ").append(HtmlUtils.htmlEscape(accountNo)).append("</li>");
            }
            if (!accountHolder.isBlank()) {
                transferHtml.append("<li><strong>Chủ tài khoản:</strong> ").append(HtmlUtils.htmlEscape(accountHolder)).append("</li>");
            }
            if (!effectiveRef.isBlank()) {
                transferHtml.append("<li><strong>Nội dung chuyển khoản:</strong> <code>").append(HtmlUtils.htmlEscape(effectiveRef)).append("</code></li>");
            }
            transferHtml.append("</ul>");
            if (qrReady) {
                transferHtml.append("<p style=\"margin:10px 0 0 0;font-size:13px;color:#1e40af;\">Mã QR chuyển khoản VietQR (<strong>vietqr-thanh-toan.png</strong>) được đính kèm trong email này để bạn quét nhanh bằng ứng dụng ngân hàng.</p>");
            }
            transferHtml.append("</div>");
        }

        String plainBody = "Hóa đơn " + invoiceNumber
            + " cho phòng " + roomDisplay
            + " (kỳ " + periodDisplay + ")."
            + " Tổng tiền: " + totalFormatted
            + ", đã trả: " + paidFormatted
            + ", còn nợ: " + remainingFormatted
            + ". Hạn thanh toán: " + dueDateFormatted
            + (effectiveRef.isBlank() ? "" : ". Mã thanh toán: " + effectiveRef)
            + (safeCustomMessage.isBlank() ? "" : ". Lời nhắn: " + safeCustomMessage)
            + ". Xem chi tiết & thanh toán: " + onlineUrl;

        String htmlBody = """
            <div style="font-family:Arial,sans-serif;line-height:1.6;color:#1f2937;max-width:640px;margin:0 auto;">
              <h2 style="color:#1d4ed8;">%s</h2>
              <p>Xin chào <strong>%s</strong>,</p>
              <p>Chủ nhà gửi thông tin hóa đơn tiền phòng <strong>%s</strong> cho phòng <strong>%s</strong> (kỳ <strong>%s</strong>):</p>
              <ul>
                <li><strong>Tổng tiền hóa đơn:</strong> %s</li>
                <li><strong>Số tiền đã trả:</strong> %s</li>
                <li><strong>Số tiền còn nợ hiện tại:</strong> <strong style="color:#b91c1c;">%s</strong></li>
                <li><strong>Hạn thanh toán:</strong> %s</li>
              </ul>
              %s
              %s
              %s
              <p style="margin-top:20px;">
                <a href="%s" style="background:#1d4ed8;color:#ffffff;padding:10px 18px;text-decoration:none;border-radius:6px;display:inline-block;">Xem chi tiết hóa đơn &amp; Thanh toán</a>
              </p>
            </div>
            """.formatted(
            HtmlUtils.htmlEscape(title),
            HtmlUtils.htmlEscape(recipientName),
            HtmlUtils.htmlEscape(invoiceNumber),
            HtmlUtils.htmlEscape(roomDisplay),
            HtmlUtils.htmlEscape(periodDisplay),
            HtmlUtils.htmlEscape(totalFormatted),
            HtmlUtils.htmlEscape(paidFormatted),
            HtmlUtils.htmlEscape(remainingFormatted),
            HtmlUtils.htmlEscape(dueDateFormatted),
            lineItemsHtml,
            transferHtml.toString(),
            customMessageHtml,
            HtmlUtils.htmlEscape(onlineUrl)
        );

        return new FormattedDispatchContent(title, plainBody, htmlBody, actionUrl, qrPngBase64);
    }

    private static String renderLinesHtml(Object rawLines) {
        if (!(rawLines instanceof List<?> list) || list.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("<table style=\"width:100%;border-collapse:collapse;margin:12px 0;font-size:14px;\">");
        sb.append("<thead><tr style=\"background:#f1f5f9;text-align:left;\">");
        sb.append("<th style=\"padding:8px;border:1px solid #e2e8f0;\">Khoản phí</th>");
        sb.append("<th style=\"padding:8px;border:1px solid #e2e8f0;text-align:right;\">Thành tiền</th>");
        sb.append("</tr></thead><tbody>");
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            String name = stringVal(map.get("name"), "Khoản phí");
            long amount = longVal(map.get("amount"), 0L);
            sb.append("<tr><td style=\"padding:8px;border:1px solid #e2e8f0;\">")
                .append(HtmlUtils.htmlEscape(name))
                .append("</td><td style=\"padding:8px;border:1px solid #e2e8f0;text-align:right;\">")
                .append(HtmlUtils.htmlEscape(formatVnd(amount)))
                .append("</td></tr>");
        }
        sb.append("</tbody></table>");
        return sb.toString();
    }

    private static LocalDate parseDateOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String formatPeriod(String fromRaw, String toRaw, String dueDateRaw) {
        LocalDate from = parseDateOrNull(fromRaw);
        LocalDate to = parseDateOrNull(toRaw);
        if (from != null && to != null) {
            return from.format(DATE_FORMAT) + " - " + to.format(DATE_FORMAT);
        }
        LocalDate due = parseDateOrNull(dueDateRaw);
        return due != null ? due.format(PERIOD_FORMAT) : LocalDate.now(VN_ZONE).format(PERIOD_FORMAT);
    }

    private static String formatDate(String raw) {
        LocalDate parsed = parseDateOrNull(raw);
        return parsed != null ? parsed.format(DATE_FORMAT) : (raw == null || raw.isBlank() ? "---" : raw);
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
