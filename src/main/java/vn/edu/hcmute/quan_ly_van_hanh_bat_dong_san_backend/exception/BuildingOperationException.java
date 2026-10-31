package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

public class BuildingOperationException extends RuntimeException {
    public BuildingOperationException(String message) {
        super(message);
    }

    public BuildingOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}

