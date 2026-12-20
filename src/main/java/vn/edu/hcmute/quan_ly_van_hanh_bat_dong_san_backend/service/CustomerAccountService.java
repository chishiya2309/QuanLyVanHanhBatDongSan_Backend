package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProvisionCustomerAccountRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ResetCustomerAccountPasswordRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CustomerAccountResponse;

import java.util.UUID;

public interface CustomerAccountService {
    CustomerAccountResponse getAccount(UUID customerId);
    CustomerAccountResponse provisionAccount(UUID customerId, ProvisionCustomerAccountRequest request);
    CustomerAccountResponse lockAccount(UUID customerId);
    CustomerAccountResponse unlockAccount(UUID customerId);
    CustomerAccountResponse resetPassword(UUID customerId, ResetCustomerAccountPasswordRequest request);
}
