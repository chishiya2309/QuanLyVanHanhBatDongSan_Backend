package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateHostNotificationSettingsRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostNotificationSettingsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

public interface HostNotificationSettingsService {
    HostNotificationSettingsResponse getSettings(SessionIdentity identity);

    HostNotificationSettingsResponse updateSettings(SessionIdentity identity, UpdateHostNotificationSettingsRequest request);

    HostNotificationSettingsResponse resetSettings(SessionIdentity identity);
}
