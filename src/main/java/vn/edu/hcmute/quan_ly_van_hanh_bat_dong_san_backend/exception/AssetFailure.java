package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import java.util.Map;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.INVALID_DATA;

@Getter
public class AssetFailure extends RuntimeException {
    private final HttpStatus status;
    private final Map<String, String> fieldErrors;

    public AssetFailure(HttpStatus status, String message) {
        this(status, message, Map.of());
    }

    public AssetFailure(HttpStatus status, String message, Map<String, String> fieldErrors) {
        super(message);
        this.status = status;
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public static AssetFailure validation(Map<String, String> fields) {
        return new AssetFailure(HttpStatus.BAD_REQUEST,
                fields.size() == 1 ? fields.values().iterator().next() : INVALID_DATA, fields);
    }
}
