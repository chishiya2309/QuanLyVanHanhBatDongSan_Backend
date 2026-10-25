package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import java.util.Map;

@Getter
public class ProfileFailure extends RuntimeException {
    private final HttpStatus status;
    private final Map<String, String> fieldErrors;
    public ProfileFailure(HttpStatus status, String message) { this(status, message, Map.of()); }
    public ProfileFailure(HttpStatus status, String message, Map<String, String> fieldErrors) {
        super(message);
        this.status = status;
        this.fieldErrors = Map.copyOf(fieldErrors);
    }
}
