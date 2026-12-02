package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateContractReminderSettingsRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ContractReminderSettingsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

public interface HostContractSettingsService {
    ContractReminderSettingsResponse getSettings(SessionIdentity identity);

    ContractReminderSettingsResponse updateSettings(SessionIdentity identity, UpdateContractReminderSettingsRequest request);

    ContractReminderSettingsResponse resetSettings(SessionIdentity identity);
}
