package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PhoneNumbers;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.*;
public record GoogleRegisterRequest(
        @NotNull UUID flowId,
        @NotBlank(message = FULL_NAME_REQUIRED) @Size(max = 255, message = "Tên không được vượt quá 255 ký tự") String fullName,
        @NotBlank(message = PHONE_REQUIRED) @Pattern(regexp = PhoneNumbers.INPUT_PATTERN, message = INVALID_PHONE) String phoneNumber,
        @NotBlank(message = PASSWORD_REQUIRED) @Size(min = 8, message = SHORT_PASSWORD)
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password,
        @NotBlank(message = CONFIRM_PASSWORD_REQUIRED)
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String confirmPassword) {
    public GoogleRegisterRequest {
        fullName = fullName == null ? null : fullName.trim();
        phoneNumber = PhoneNumbers.normalize(phoneNumber);
    }
    @Override public String toString() { return "GoogleRegisterRequest[redacted]"; }
}
