package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.time.Instant;

public record HostNotificationSettingsResponse(
        boolean billingReminderEnabled,
        boolean newInvoiceNotificationEnabled,
        boolean paymentReminderEnabled,
        int paymentReminderDays,
        boolean overdueAlertEnabled,
        boolean emailEnabled,
        Instant updatedAt
) {
}
