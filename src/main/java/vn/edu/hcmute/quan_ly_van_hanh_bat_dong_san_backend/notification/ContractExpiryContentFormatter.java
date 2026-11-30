package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

public final class ContractExpiryContentFormatter {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record FormattedContractExpiry(String title, String plainBody, String actionUrl) {}

    private ContractExpiryContentFormatter() {}

    public static FormattedContractExpiry format(UUID contractId,
                                                 String contractNumber,
                                                 String roomCode,
                                                 String buildingName,
                                                 String customerFullName,
                                                 LocalDate effectiveEndDate,
                                                 long daysUntilExpiry,
                                                 BigDecimal depositRequired,
                                                 String frontendOrigin) {
        String safeContractNo = fallback(contractNumber, contractId != null ? contractId.toString() : "---");
        String roomDisplay = formatRoom(roomCode, buildingName);
        String tenantName = fallback(customerFullName, "Khách thuê");
        String endDateStr = effectiveEndDate != null ? effectiveEndDate.format(DATE_FORMAT) : "---";
        String depositStr = formatVnd(depositRequired == null ? BigDecimal.ZERO : depositRequired);
        String actionUrl = "/rental-contracts?detailId=" + contractId;
        String fullUrl = normalizeOrigin(frontendOrigin) + actionUrl;

        String title = truncateTitle("Nhắc nhở: Hợp đồng sắp hết hạn (còn " + daysUntilExpiry + " ngày)");
        String plainBody = "Hợp đồng thuê " + safeContractNo
            + " tại phòng " + roomDisplay
            + " (khách thuê: " + tenantName + ")"
            + " sẽ hết hạn vào ngày " + endDateStr
            + " (còn " + daysUntilExpiry + " ngày)."
            + " Tiền cọc hợp đồng: " + depositStr + "."
            + " Vui lòng xem chi tiết để gia hạn hoặc thanh lý hợp đồng tại: " + fullUrl;

        return new FormattedContractExpiry(title, plainBody, actionUrl);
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
