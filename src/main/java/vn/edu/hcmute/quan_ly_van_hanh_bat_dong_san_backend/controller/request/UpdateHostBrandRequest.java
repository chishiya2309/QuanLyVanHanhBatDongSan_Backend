package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateHostBrandRequest(
        @NotBlank(message = "BRAND_NAME_REQUIRED")
        @Size(max = 255, message = "BRAND_NAME_INVALID")
        String businessName,

        @Size(max = 1000, message = "BRAND_OFFICE_ADDRESS_INVALID")
        String officeAddress,

        @NotBlank(message = "BRAND_CONTACT_INVALID")
        @Pattern(regexp = "^(\\+84|0)[0-9]{8,14}$|^\\+[1-9][0-9]{7,14}$", message = "BRAND_CONTACT_INVALID")
        String businessPhone,

        @NotBlank(message = "BRAND_CONTACT_INVALID")
        @Email(message = "BRAND_CONTACT_INVALID")
        @Size(max = 254, message = "BRAND_CONTACT_INVALID")
        String businessEmail,

        String logoUrl,
        String logoObjectKey,
        boolean removeLogo
) {
}
