package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Getter
public final class InvoiceIssuanceFailure extends ResponseStatusException {
    private final String code;

    public InvoiceIssuanceFailure(HttpStatus status, String code, String message) {
        super(status, message);
        this.code = code;
    }
}
