package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChangePasswordMessages;

@Schema(description = "Yêu cầu đổi mật khẩu")
public record ChangePasswordRequest(
        @Schema(description = "Mật khẩu hiện tại", example = "OldP@ssw0rd")
        @NotBlank(message = ChangePasswordMessages.CURRENT_PASSWORD_REQUIRED)
        String currentPassword,

        @Schema(description = "Mật khẩu mới (tối thiểu 8 ký tự, tối đa 72 byte UTF-8)", example = "NewP@ssw0rd123")
        @NotBlank(message = ChangePasswordMessages.NEW_PASSWORD_REQUIRED)
        String newPassword,

        @Schema(description = "Xác nhận mật khẩu mới (phải khớp với mật khẩu mới)", example = "NewP@ssw0rd123")
        @NotBlank(message = ChangePasswordMessages.CONFIRM_PASSWORD_REQUIRED)
        String confirmPassword
) {
    @Override
    public String toString() {
        return "ChangePasswordRequest[redacted]";
    }
}
