package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.NonNull;
import java.util.Locale;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.*;

public record HostRegistrationRequest(
        @NotBlank(message = FULL_NAME_REQUIRED)
        @Size(max = 255, message = "Họ và tên không được vượt quá 255 ký tự")
        @Schema(example = "Nguyễn Văn An") String fullName,

        @NotBlank(message = EMAIL_REQUIRED)
        @Email(message = INVALID_EMAIL)
        @Size(max = 254, message = INVALID_EMAIL)
        @Schema(example = "host@example.com") String email,

        @NotBlank(message = PHONE_REQUIRED)
        @Pattern(regexp = "^\\+[1-9][0-9]{1,14}$", message = INVALID_PHONE)
        @Schema(description = "E.164: dấu + và tối đa 15 chữ số, bao gồm mã quốc gia", example = "+84901234567")
        String phoneNumber,

        @NotBlank(message = PASSWORD_REQUIRED)
        @Size(min = 8, message = SHORT_PASSWORD)
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, minLength = 8, format = "password") String password,

        @NotBlank(message = CONFIRM_PASSWORD_REQUIRED)
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, format = "password") String confirmPassword) {

    public HostRegistrationRequest {
        fullName = fullName == null ? null : fullName.trim();
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        phoneNumber = phoneNumber == null ? null : phoneNumber.trim();
    }

    @Override
    public @NonNull String toString() {
        return "HostRegistrationRequest[redacted]";
    }
}
