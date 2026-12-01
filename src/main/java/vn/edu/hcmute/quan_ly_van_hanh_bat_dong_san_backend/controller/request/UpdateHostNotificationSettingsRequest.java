package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateHostNotificationSettingsRequest(
        @NotNull(message = "NOTIFICATION_SETTING_REQUIRED")
        Boolean billingReminderEnabled,

        @NotNull(message = "NOTIFICATION_SETTING_REQUIRED")
        Boolean newInvoiceNotificationEnabled,

        Boolean paymentReminderEnabled,

        @NotNull(message = "PAYMENT_REMINDER_DAYS_INVALID")
        @Min(value = 0, message = "PAYMENT_REMINDER_DAYS_INVALID")
        Integer paymentReminderDays,

        Boolean overdueAlertEnabled,

        @NotNull(message = "NOTIFICATION_SETTING_REQUIRED")
        Boolean emailEnabled
) {
}
