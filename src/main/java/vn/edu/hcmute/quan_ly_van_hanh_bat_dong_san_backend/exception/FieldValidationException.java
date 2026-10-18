package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;

import java.util.Map;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.INVALID;

@Getter
public class FieldValidationException extends RuntimeException {
    private final Map<String, String> fieldErrors;

    public FieldValidationException(String field, String message) {
        super(INVALID);
        this.fieldErrors = Map.of(field, message);
    }

}
