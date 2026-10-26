package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ResetPasswordRequest;

public interface PasswordResetService {
    void requestReset(String email);
    void validateToken(String token);
    void reset(ResetPasswordRequest request);
}
