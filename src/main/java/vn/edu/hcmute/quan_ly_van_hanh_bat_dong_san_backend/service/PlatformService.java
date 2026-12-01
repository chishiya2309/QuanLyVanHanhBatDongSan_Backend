package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.SettingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PlatformSettingResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

import java.util.List;
import java.util.UUID;

public interface PlatformService {
    List<PlatformSettingResponse> listSettings(SessionIdentity identity, String keyword, SettingType type);

    PlatformSettingResponse updateSetting(String key, String value, UUID adminAccountId);

    PlatformSettingResponse updateSetting(SessionIdentity identity, String key, String value);

    PlatformSettingResponse resetSetting(SessionIdentity identity, String key);

    boolean getBoolean(String key, boolean defaultValue);

    int getInt(String key, int defaultValue);

    String getString(String key, String defaultValue);
}
