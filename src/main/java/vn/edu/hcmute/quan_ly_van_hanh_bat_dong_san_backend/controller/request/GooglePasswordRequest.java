package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import java.util.UUID;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.*;
public record GooglePasswordRequest(
        @NotNull UUID flowId,
        @NotBlank(message = PASSWORD_REQUIRED) @Size(min = 8, message = SHORT_PASSWORD)
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password,
        @NotBlank(message = CONFIRM_PASSWORD_REQUIRED)
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String confirmPassword) {
    @Override public String toString() { return "GooglePasswordRequest[redacted]"; }
}
