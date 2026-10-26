package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;

public record ValidatePasswordResetTokenRequest(
        @Schema(description = "Token từ fragment của liên kết email", accessMode = Schema.AccessMode.WRITE_ONLY)
        String token) {
    @Override public String toString() { return "ValidatePasswordResetTokenRequest[redacted]"; }
}
