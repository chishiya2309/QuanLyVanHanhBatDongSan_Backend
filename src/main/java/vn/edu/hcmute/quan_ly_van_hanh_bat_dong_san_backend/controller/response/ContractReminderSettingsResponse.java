package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.time.Instant;
import java.util.List;

public record ContractReminderSettingsResponse(
        int expiryThresholdDays,
        boolean contractReminderEnabled,
        List<Integer> contractReminderDays,
        Instant updatedAt
) {
}
