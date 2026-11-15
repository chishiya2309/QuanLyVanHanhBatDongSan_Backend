package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.usage;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import java.util.Map;

@Getter
public class UsageFailure extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final Map<String, String> fields;

    public UsageFailure(HttpStatus status, String code, String message) {
        this(status, code, message, Map.of());
    }

    public UsageFailure(HttpStatus status, String code, String message, Map<String, String> fields) {
        super(message);
        this.status = status;
        this.code = code;
        this.fields = fields;
    }

    public static UsageFailure invalid(String field, String message) {
        return new UsageFailure(HttpStatus.BAD_REQUEST, "INVALID_DATA", message, Map.of(field, message));
    }

    public static UsageFailure invalidQuantity(String message) {
        return new UsageFailure(HttpStatus.BAD_REQUEST, "INVALID_QUANTITY", message, Map.of("quantity", message));
    }

    public static UsageFailure invalidAmount(String message) {
        return new UsageFailure(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", message, Map.of("amount", message));
    }

    public static UsageFailure emptyDescription(String message) {
        return new UsageFailure(HttpStatus.BAD_REQUEST, "EMPTY_ADJUSTMENT_DESCRIPTION", message, Map.of("description", message));
    }

    public static UsageFailure missing(String message) {
        return new UsageFailure(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    public static UsageFailure conflict(String code, String message) {
        return new UsageFailure(HttpStatus.CONFLICT, code, message);
    }
}
