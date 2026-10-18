package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;

import java.util.Map;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.DUPLICATE;

@Getter
public class DuplicateResourceException extends RuntimeException {
    private final Map<String, String> fieldErrors;

    public DuplicateResourceException(Map<String, String> fieldErrors) {
        super(fieldErrors.size() == 1 ? fieldErrors.values().iterator().next() : DUPLICATE);
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

}
