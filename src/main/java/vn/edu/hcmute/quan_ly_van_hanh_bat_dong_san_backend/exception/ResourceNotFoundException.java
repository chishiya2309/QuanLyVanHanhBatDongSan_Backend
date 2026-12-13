package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

public class ResourceNotFoundException extends RuntimeException{
    private final String field;

    public ResourceNotFoundException(String message) {
        this(message, null);
    }

    public ResourceNotFoundException(String message, String field) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}

