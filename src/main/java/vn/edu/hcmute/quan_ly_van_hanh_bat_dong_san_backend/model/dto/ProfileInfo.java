package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** A complete profile replacement; null clears an optional field. */
public record ProfileInfo(
        @NotBlank String fullName,
        String phone,
        @NotBlank @Email String email,
        String address,
        String avatarUrl
) {
}
