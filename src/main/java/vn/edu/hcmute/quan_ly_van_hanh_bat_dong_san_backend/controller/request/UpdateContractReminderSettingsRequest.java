package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public record UpdateContractReminderSettingsRequest(
        @NotNull(message = "CONTRACT_THRESHOLD_INVALID")
        Integer expiryThresholdDays,

        @NotNull(message = "CONTRACT_REMINDER_ENABLED_REQUIRED")
        Boolean contractReminderEnabled,

        List<Integer> contractReminderDays
) {
}
