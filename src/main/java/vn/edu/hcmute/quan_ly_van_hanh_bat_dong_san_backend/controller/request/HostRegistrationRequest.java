package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.NonNull;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PhoneNumbers;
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
        @Pattern(regexp = PhoneNumbers.INPUT_PATTERN, message = INVALID_PHONE)
        @Schema(description = "Di động Việt Nam dạng 0[35789] và đủ 10 chữ số, hoặc số quốc tế E.164; chuẩn hóa về E.164 trước khi kiểm tra trùng và lưu", example = "0347983243")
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
        phoneNumber = PhoneNumbers.normalize(phoneNumber);
    }

    @Override
    public @NonNull String toString() {
        return "HostRegistrationRequest[redacted]";
    }
}
