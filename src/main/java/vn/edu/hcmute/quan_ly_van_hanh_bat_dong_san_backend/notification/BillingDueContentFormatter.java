package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

public final class BillingDueContentFormatter {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record FormattedBillingDue(String title, String plainBody, String actionUrl) {}

    private BillingDueContentFormatter() {}

    public static FormattedBillingDue formatNewBilling(String contractNumber,
                                                       String roomCode,
                                                       String buildingName,
                                                       String customerFullName,
                                                       LocalDate cycleStart,
                                                       LocalDate cycleEnd,
                                                       String frontendOrigin) {
        String safeRoom = fallback(roomCode, "---");
        String roomDisplay = formatRoom(roomCode, buildingName);
        String tenantName = fallback(customerFullName, "Khách thuê");
        String contractNo = fallback(contractNumber, "---");
        String startStr = cycleStart != null ? cycleStart.format(DATE_FORMAT) : "---";
        String endStr = cycleEnd != null ? cycleEnd.format(DATE_FORMAT) : "---";
        String actionUrl = "/invoices/host?view=schedule";
        String fullUrl = normalizeOrigin(frontendOrigin) + actionUrl;

        String title = truncateTitle("Nhắc nhở: Đến kỳ lập hóa đơn cho phòng " + safeRoom);
        String body = "Hợp đồng " + contractNo
            + " tại phòng " + roomDisplay
            + " (khách thuê: " + tenantName + ")"
            + " đã đến kỳ lập hóa đơn từ " + startStr + " đến " + endStr
            + ". Tình trạng: chưa lập hóa đơn / chưa nhập chỉ số điện nước."
            + " Vui lòng lập hóa đơn tại: " + fullUrl;

        return new FormattedBillingDue(title, body, actionUrl);
    }

    public static FormattedBillingDue formatDraftReview(UUID draftInvoiceId,
                                                        String contractNumber,
                                                        String roomCode,
                                                        String buildingName,
                                                        String customerFullName,
                                                        LocalDate cycleStart,
                                                        LocalDate cycleEnd,
                                                        String frontendOrigin) {
        String safeRoom = fallback(roomCode, "---");
        String roomDisplay = formatRoom(roomCode, buildingName);
        String tenantName = fallback(customerFullName, "Khách thuê");
        String contractNo = fallback(contractNumber, "---");
        String startStr = cycleStart != null ? cycleStart.format(DATE_FORMAT) : "---";
        String endStr = cycleEnd != null ? cycleEnd.format(DATE_FORMAT) : "---";
        String actionUrl = draftInvoiceId != null
            ? "/invoices/host/" + draftInvoiceId
            : "/invoices/host?view=schedule";
        String fullUrl = normalizeOrigin(frontendOrigin) + actionUrl;

        String title = truncateTitle("Nhắc nhở: Hóa đơn nháp phòng " + safeRoom + " đang chờ duyệt phát hành");
        String body = "Nhắc nhở: Hóa đơn nháp kỳ " + startStr + "-" + endStr
            + " phòng " + roomDisplay
            + " (hợp đồng " + contractNo + ", khách thuê: " + tenantName + ")"
            + " đang chờ nhập chỉ số công tơ điện nước hoặc duyệt phát hành."
            + " Vui lòng kiểm tra tại: " + fullUrl;

        return new FormattedBillingDue(title, body, actionUrl);
    }

    private static String formatRoom(String roomCode, String buildingName) {
        String r = fallback(roomCode, "---");
        if (buildingName == null || buildingName.isBlank()) {
            return r;
        }
        return r + " - " + buildingName.trim();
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
