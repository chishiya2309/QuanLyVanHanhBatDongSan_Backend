package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiryThresholdResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

public interface HostExpirySettingsService {
    ExpiryThresholdResponse get(SessionIdentity identity);
    ExpiryThresholdResponse update(SessionIdentity identity, int days);
}
