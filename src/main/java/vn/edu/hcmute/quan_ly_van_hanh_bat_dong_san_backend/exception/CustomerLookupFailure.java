package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import org.springframework.http.HttpStatus;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerLookupMessages.INCONSISTENT;

public class CustomerLookupFailure extends CustomerFailure {
    public CustomerLookupFailure() { super(HttpStatus.INTERNAL_SERVER_ERROR, INCONSISTENT); }
}
