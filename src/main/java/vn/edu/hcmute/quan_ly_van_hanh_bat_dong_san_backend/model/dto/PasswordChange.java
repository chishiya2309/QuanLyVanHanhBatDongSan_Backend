package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import jakarta.validation.constraints.NotBlank;

public record PasswordChange(
        @NotBlank String oldPassword,
        @NotBlank String newPassword
) {
    @Override
    public String toString() {
        return "PasswordChange[oldPassword=<redacted>, newPassword=<redacted>]";
    }
}
