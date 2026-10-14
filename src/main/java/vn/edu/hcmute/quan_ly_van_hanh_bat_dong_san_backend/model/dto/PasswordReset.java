package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import jakarta.validation.constraints.NotBlank;

public record PasswordReset(
        @NotBlank String token,
        @NotBlank String newPassword
) {
    @Override
    public String toString() {
        return "PasswordReset[token=<redacted>, newPassword=<redacted>]";
    }
}
