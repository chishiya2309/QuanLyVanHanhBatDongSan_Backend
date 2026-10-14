package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record Registration(
        @NotBlank String loginName,
        @NotBlank String password,
        @NotBlank String fullName,
        @NotBlank @Email String email,
        String phone
) {
    @Override
    public String toString() {
        return "Registration[loginName=" + loginName + ", password=<redacted>]";
    }
}
