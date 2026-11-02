package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

public class PropertyOperationException extends RuntimeException {
    public PropertyOperationException(String message) {
        super(message);
    }

    public PropertyOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}

