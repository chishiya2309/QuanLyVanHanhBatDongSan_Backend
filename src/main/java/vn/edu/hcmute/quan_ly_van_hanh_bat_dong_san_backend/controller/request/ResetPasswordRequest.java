package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PasswordResetMessages.*;

public record ResetPasswordRequest(
        @Schema(accessMode = Schema.AccessMode.WRITE_ONLY) String token,
        @NotBlank(message = NEW_PASSWORD_REQUIRED)
        @Schema(format = "password", accessMode = Schema.AccessMode.WRITE_ONLY) String newPassword,
        @NotBlank(message = CONFIRM_PASSWORD_REQUIRED)
        @Schema(format = "password", accessMode = Schema.AccessMode.WRITE_ONLY) String confirmPassword) {
    @Override public String toString() { return "ResetPasswordRequest[redacted]"; }
}
