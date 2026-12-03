package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.SettingType;

import java.time.Instant;
import java.util.UUID;

public record PlatformSettingResponse(
        String key,
        String value,
        String defaultValue,
        SettingType type,
        String description,
        UUID updatedByAccountId,
        String updatedByLoginName,
        Instant updatedAt
) {
}
