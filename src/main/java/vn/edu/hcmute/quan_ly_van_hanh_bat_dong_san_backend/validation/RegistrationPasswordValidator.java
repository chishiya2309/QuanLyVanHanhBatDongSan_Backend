package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FieldValidationException;
import java.nio.charset.StandardCharsets;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.*;

public final class RegistrationPasswordValidator {
    private RegistrationPasswordValidator() {}
    public static void validate(String password, String confirmation) {
        if (password == null || password.isBlank()) throw new FieldValidationException("password", PASSWORD_REQUIRED);
        if (password.length() < 8) throw new FieldValidationException("password", SHORT_PASSWORD);
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) throw new FieldValidationException("password", LONG_PASSWORD);
        if (confirmation == null || confirmation.isBlank()) throw new FieldValidationException("confirmPassword", CONFIRM_PASSWORD_REQUIRED);
        if (!password.equals(confirmation)) throw new FieldValidationException("confirmPassword", PASSWORD_MISMATCH);
    }
}
