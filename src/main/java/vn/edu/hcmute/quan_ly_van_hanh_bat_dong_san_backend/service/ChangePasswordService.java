package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ChangePasswordRequest;
import java.util.UUID;

public interface ChangePasswordService {
    void changePassword(UUID accountId, ChangePasswordRequest request);
}
