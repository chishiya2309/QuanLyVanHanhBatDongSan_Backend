package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.util.Map;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomPaymentPolicy;

public interface PaymentPolicyValidation {
    void methods(boolean cash, boolean transfer);

    FundingSource source(Map<UUID, FundingSource> sources, UUID id, FundingType type, boolean enabled);

    void configured(RoomPaymentPolicy policy);
}
