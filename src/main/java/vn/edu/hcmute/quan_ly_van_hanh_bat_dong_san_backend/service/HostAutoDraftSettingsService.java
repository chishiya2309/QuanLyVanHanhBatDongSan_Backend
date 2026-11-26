package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

import java.time.Instant;

public interface HostAutoDraftSettingsService {
    record AutoDraftSettingsResponse(boolean autoDraftEnabled, Instant updatedAt) {}

    AutoDraftSettingsResponse getSettings(SessionIdentity identity);

    AutoDraftSettingsResponse updateSettings(SessionIdentity identity, boolean enabled);
}
