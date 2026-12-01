package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateHostBillingSettingsRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostBillingSettingsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ProratePreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

import java.math.BigDecimal;

public interface HostBillingSettingsService {
    HostBillingSettingsResponse getSettings(SessionIdentity identity);

    HostBillingSettingsResponse updateSettings(SessionIdentity identity, UpdateHostBillingSettingsRequest request);

    HostBillingSettingsResponse resetSettings(SessionIdentity identity);

    ProratePreviewResponse previewProrate(SessionIdentity identity, BigDecimal monthlyRent, int stayedDays, int year, int month);
}
