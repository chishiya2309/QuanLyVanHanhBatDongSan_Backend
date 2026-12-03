package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProrateMode;

import java.time.Instant;

public record HostBillingSettingsResponse(
        int invoiceDueDays,
        ProrateMode prorateMode,
        boolean autoDraft,
        Instant updatedAt
) {
}
