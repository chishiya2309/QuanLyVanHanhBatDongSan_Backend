package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.IdentityType;

import java.time.LocalDate;

public record CustomerInfo(
        @NotBlank String fullName,
        String phone,
        @Email String email,
        IdentityType identityType,
        String identityNo,
        LocalDate birthDate,
        String address,
        String note
) {
}
