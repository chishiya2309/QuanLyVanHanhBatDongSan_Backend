package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.constraints.NotNull;

public record UpdatePlatformSettingRequest(
        @NotNull(message = "PLATFORM_SETTING_VALUE_INVALID")
        String value
) {
}
