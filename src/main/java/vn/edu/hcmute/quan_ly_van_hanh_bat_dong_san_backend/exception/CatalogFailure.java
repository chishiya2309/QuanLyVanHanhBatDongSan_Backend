package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import java.util.Map;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogMessages.INVALID_DATA;

@Getter
public class CatalogFailure extends RuntimeException {
    private final HttpStatus status;
    private final Map<String, String> fieldErrors;
    public CatalogFailure(HttpStatus status, String message) { this(status, message, Map.of()); }
    public CatalogFailure(HttpStatus status, String message, Map<String, String> fields) {
        super(message);
        this.status = status;
        this.fieldErrors = Map.copyOf(fields);
    }
    public static CatalogFailure validation(Map<String, String> fields) {
        return new CatalogFailure(HttpStatus.BAD_REQUEST, INVALID_DATA, fields);
    }
}
