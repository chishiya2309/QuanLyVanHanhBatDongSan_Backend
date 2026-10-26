package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PasswordResetMessages.*;

public record ForgotPasswordRequest(
        @NotBlank(message = EMAIL_REQUIRED) @Email(message = EMAIL_INVALID)
        @Size(max = 254, message = EMAIL_INVALID)
        @Schema(example = "user@example.com") String email) {
    public ForgotPasswordRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    @Override public String toString() { return "ForgotPasswordRequest[redacted]"; }
}
