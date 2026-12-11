package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.LoginIdentifierNormalizer;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.*;

public record LoginRequest(
        @NotBlank(message = LOGIN_REQUIRED) @Size(max = 255, message = INVALID_PAYLOAD)
        String loginName,
        @NotBlank(message = PASSWORD_REQUIRED)
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, format = "password") String password) {
    public LoginRequest {
        loginName = LoginIdentifierNormalizer.normalizeForLookup(loginName);
    }

    @Override public String toString() { return "LoginRequest[redacted]"; }
}
