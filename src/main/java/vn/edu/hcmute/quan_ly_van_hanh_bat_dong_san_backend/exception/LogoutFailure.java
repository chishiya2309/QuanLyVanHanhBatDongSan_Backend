package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.LOGOUT_FAILURE;

public class LogoutFailure extends RuntimeException {
    public LogoutFailure(RuntimeException cause) {
        super(LOGOUT_FAILURE, cause);
    }
}
