package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import java.util.Map;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerMessages.INVALID_DATA;

@Getter
public class CustomerFailure extends RuntimeException {
    private final HttpStatus status;
    private final Map<String, String> fieldErrors;
    public CustomerFailure(HttpStatus status, String message) { this(status, message, Map.of()); }
    public CustomerFailure(HttpStatus status, String message, Map<String, String> fields) {
        super(message);
        this.status = status;
        this.fieldErrors = Map.copyOf(fields);
    }
    public static CustomerFailure validation(Map<String, String> fields) {
        return new CustomerFailure(HttpStatus.BAD_REQUEST, INVALID_DATA, fields);
    }
}
