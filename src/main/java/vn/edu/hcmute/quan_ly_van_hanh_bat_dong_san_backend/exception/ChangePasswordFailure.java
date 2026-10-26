package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import java.util.Map;

@Getter
public class ChangePasswordFailure extends RuntimeException {
    private final HttpStatus status;
    private final Map<String, String> fieldErrors;

    public ChangePasswordFailure(HttpStatus status, String message) {
        super(message);
        this.status = status;
        this.fieldErrors = Map.of();
    }

    public ChangePasswordFailure(HttpStatus status, String message, Map<String, String> fieldErrors) {
        super(message);
        this.status = status;
        this.fieldErrors = fieldErrors != null ? fieldErrors : Map.of();
    }
}
