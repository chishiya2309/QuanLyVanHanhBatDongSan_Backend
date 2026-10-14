package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Optional contact fields follow the Host entity's cardinalities. */
public record BrandInfo(
        @NotBlank String businessName,
        String officeAddress,
        String phone,
        @Email String email,
        String logoUrl
) {
}
