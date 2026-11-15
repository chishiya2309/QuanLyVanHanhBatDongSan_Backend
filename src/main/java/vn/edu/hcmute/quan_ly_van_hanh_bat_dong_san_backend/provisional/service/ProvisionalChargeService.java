package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.dto.*;
import java.util.UUID;
public interface ProvisionalChargeService {
    ProvisionalPeriodListResult getHostUnclosedPeriods();
    ProvisionalChargeDetailResponse getHostProvisionalDetail(UUID periodId);
    ProvisionalPeriodListResult getCustomerUnclosedPeriods();
    ProvisionalChargeDetailResponse getCustomerProvisionalDetail(UUID periodId);
}
