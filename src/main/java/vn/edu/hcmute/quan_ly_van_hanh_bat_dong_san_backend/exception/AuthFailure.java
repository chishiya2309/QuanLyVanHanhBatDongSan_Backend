package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;

@Getter
public class AuthFailure extends AuthenticationException {
    private final HttpStatus status;

    public AuthFailure(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

}
