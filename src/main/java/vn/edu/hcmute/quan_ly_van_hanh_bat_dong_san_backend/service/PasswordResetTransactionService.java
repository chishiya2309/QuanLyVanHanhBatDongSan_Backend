package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ResetPasswordRequest;
import java.util.Optional;

public interface PasswordResetTransactionService {
    Optional<IssuedReset> issue(String email);
    void validateToken(String token);
    void reset(ResetPasswordRequest request);

    record IssuedReset(String recipient, String token) {
        @Override public String toString() { return "IssuedReset[redacted]"; }
    }
}
