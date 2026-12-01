package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UpdateHostBillingSettingsRequest(
        @NotNull(message = "BILLING_DUE_DAYS_INVALID")
        @Min(value = 1, message = "BILLING_DUE_DAYS_INVALID")
        @Max(value = 90, message = "BILLING_DUE_DAYS_INVALID")
        Integer invoiceDueDays,

        @NotBlank(message = "BILLING_PRORATE_MODE_INVALID")
        String prorateMode,

        @NotNull(message = "BILLING_AUTO_DRAFT_REQUIRED")
        Boolean autoDraft
) {
}
