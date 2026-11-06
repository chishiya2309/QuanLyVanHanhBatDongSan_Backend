package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateServicePolicyRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ServicePolicyResponse;
import java.util.UUID;

public interface ServicePolicyService {
    ServicePolicyResponse get(UUID serviceId);
    ServicePolicyResponse update(UUID serviceId, UpdateServicePolicyRequest request);
}
