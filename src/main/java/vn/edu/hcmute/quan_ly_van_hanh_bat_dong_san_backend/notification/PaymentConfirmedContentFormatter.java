package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.PaymentConfirmedEvent;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.PaymentMethodType;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class PaymentConfirmedContentFormatter {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter PERIOD_FORMAT = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    public record FormattedPaymentConfirmation(String title, String plainBody, String actionUrl) {}

    private PaymentConfirmedContentFormatter() {}

    public static FormattedPaymentConfirmation format(PaymentConfirmedEvent event, String frontendOrigin) {
        BigDecimal amount = event.amount() == null ? BigDecimal.ZERO : event.amount();
        BigDecimal remaining = event.remaining() == null ? BigDecimal.ZERO : event.remaining();
        boolean settled = remaining.compareTo(BigDecimal.ZERO) == 0;

        LocalDate periodDate = event.dueDate() != null
            ? event.dueDate()
            : (event.paidAt() != null ? event.paidAt().atZone(VN_ZONE).toLocalDate() : LocalDate.now(VN_ZONE));
        String periodLabel = periodDate.format(PERIOD_FORMAT);
        String amountStr = formatVnd(amount);
        String remainingStr = formatVnd(remaining);
        String roomDisplay = formatRoom(event.roomCode(), event.buildingName());
        String invoiceNo = fallback(event.invoiceNumber(), event.invoiceId() != null ? event.invoiceId().toString() : "---");
        String paidAtStr = formatInstant(event.paidAt());
        String actionUrl = "/invoices/customer/" + event.invoiceId();
        String fullUrl = normalizeOrigin(frontendOrigin) + actionUrl;

        String title;
        String body;

        if (settled) {
            title = truncateTitle("Xác nhận thanh toán thành công - Hóa đơn kỳ " + periodLabel + " đã tất toán");
            if (event.method() == PaymentMethodType.CASH) {
                body = "Host đã xác nhận thu " + amountStr + " tiền mặt cho hóa đơn kỳ " + periodLabel
                    + " (" + invoiceNo + ", phòng " + roomDisplay + ") lúc " + paidAtStr
                    + ". Số dư nợ còn lại: 0 VND (hóa đơn đã tất toán). Xem biên nhận tại: " + fullUrl;
            } else {
                body = "Đã xác nhận thanh toán chuyển khoản ngân hàng " + amountStr + " cho hóa đơn kỳ " + periodLabel
                    + " (" + invoiceNo + ", phòng " + roomDisplay + ") lúc " + paidAtStr
                    + ". Số dư nợ còn lại: 0 VND (hóa đơn đã tất toán). Xem biên nhận tại: " + fullUrl;
            }
        } else {
            title = truncateTitle("Xác nhận nhận tiền thanh toán đợt - Hóa đơn kỳ " + periodLabel);
            String dueStr = event.dueDate() != null ? event.dueDate().format(DATE_FORMAT) : "---";
            if (event.method() == PaymentMethodType.CASH) {
                body = "Host đã xác nhận thu " + amountStr + " tiền mặt cho hóa đơn kỳ " + periodLabel
                    + " (" + invoiceNo + ", phòng " + roomDisplay + ") lúc " + paidAtStr
                    + ". Số dư nợ còn lại: " + remainingStr
                    + ". Vui lòng thanh toán phần còn lại trước hạn " + dueStr + ". Xem chi tiết tại: " + fullUrl;
            } else {
                body = "Đã nhận thanh toán chuyển khoản ngân hàng " + amountStr + " cho hóa đơn kỳ " + periodLabel
                    + " (" + invoiceNo + ", phòng " + roomDisplay + ") lúc " + paidAtStr
                    + ". Số dư nợ còn lại: " + remainingStr
                    + ". Vui lòng thanh toán phần còn lại trước hạn " + dueStr + ". Xem chi tiết tại: " + fullUrl;
            }
        }

        return new FormattedPaymentConfirmation(title, body, actionUrl);
    }

    private static String formatRoom(String roomCode, String buildingName) {
        String r = fallback(roomCode, "---");
        if (buildingName == null || buildingName.isBlank()) {
            return r;
        }
        return r + " - " + buildingName.trim();
    }

    private static String formatVnd(BigDecimal amount) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"));
        nf.setMaximumFractionDigits(0);
        return nf.format(amount) + " VND";
    }

    private static String formatInstant(Instant instant) {
        Instant effective = instant != null ? instant : Instant.now();
        return effective.atZone(VN_ZONE).format(DATETIME_FORMAT);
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
