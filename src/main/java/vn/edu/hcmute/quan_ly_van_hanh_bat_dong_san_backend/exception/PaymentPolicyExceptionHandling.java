package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.sql.SQLException;
import java.time.Clock;
import java.util.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.PaymentPolicyController;

@RestControllerAdvice(assignableTypes=PaymentPolicyController.class) @Order(Ordered.HIGHEST_PRECEDENCE)
public class PaymentPolicyExceptionHandling extends FundingExceptionHandling {
    public PaymentPolicyExceptionHandling(Clock clock) { super(clock); }

    @Override @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> unexpected(Exception failure, HttpServletRequest request) {
        if (failure instanceof org.springframework.security.access.AccessDeniedException)
            return business(new FundingFailure(HttpStatus.FORBIDDEN, "FORBIDDEN", "Chỉ Host có quyền thiết lập thanh toán theo phòng."), request);
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.springframework.dao.ConcurrencyFailureException
                    || cause instanceof jakarta.persistence.OptimisticLockException
                    || cause instanceof jakarta.persistence.PessimisticLockException
                    || cause instanceof jakarta.persistence.LockTimeoutException)
                return business(PaymentPolicyFailure.stale(), request);
            if (cause instanceof SQLException sql) {
                if (Set.of("40001", "40P01", "55P03", "23505").contains(Objects.toString(sql.getSQLState(), "")))
                    return business(PaymentPolicyFailure.stale(), request);
                if (Objects.toString(sql.getMessage(), "").contains("ck_funding_source_inactive"))
                    return business(PaymentPolicyFailure.invalid("body", PaymentPolicyFailure.INACTIVE), request);
            }
        }
        // Reuse the existing sanitized storage error response and logging.
        return super.unexpected(failure, request);
    }
    @Override @ExceptionHandler({org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> invalid(Exception failure, HttpServletRequest request) {
        return business(PaymentPolicyFailure.invalid("body", "Dữ liệu hoặc định danh không hợp lệ."), request);
    }
}
