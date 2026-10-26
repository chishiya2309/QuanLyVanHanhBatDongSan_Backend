package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class HostAccountFailure extends RuntimeException {
    private final HttpStatus status;

    public HostAccountFailure(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
