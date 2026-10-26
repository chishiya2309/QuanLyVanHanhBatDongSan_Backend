package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@Getter
public class PasswordResetFailure extends RuntimeException {
    private final HttpStatus status;
    private final Map<String, String> fieldErrors;

    public PasswordResetFailure(String message) { this(HttpStatus.BAD_REQUEST, message, Map.of()); }

    public PasswordResetFailure(HttpStatus status, String message, Map<String, String> fieldErrors) {
        super(message);
        this.status = status;
        this.fieldErrors = Collections.unmodifiableMap(new LinkedHashMap<>(fieldErrors));
    }
}
