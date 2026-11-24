package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tools.jackson.core.JacksonException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerAccountMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.CustomerAccountController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.CustomerController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.CustomerLookupController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.CustomerRentalProfileController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Customer;
import java.time.Clock;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerMessages.*;

@RestControllerAdvice(assignableTypes = {CustomerController.class, CustomerAccountController.class,
        CustomerLookupController.class, CustomerRentalProfileController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
@Slf4j
public class CustomerExceptionHandling {
    private final Clock clock;
    @ExceptionHandler(CustomerFailure.class)
    public ResponseEntity<ErrorResponse> business(CustomerFailure failure, HttpServletRequest request) {
        var response = error(failure.getStatus(), failure.getMessage(), failure.getFieldErrors(), request);
        if (failure instanceof CustomerLookupFailure) {
            assert response.getBody() != null;
            response.getBody().setCode("RENTAL_DATA_INCONSISTENT");
        }
        return response;
    }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> unreadable(HttpMessageNotReadableException failure, HttpServletRequest request) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause())
            if (cause instanceof CustomerFailure business) return business(business, request);
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof JacksonException mapping && !mapping.getPath().isEmpty()) {
                var field = mapping.getPath().getLast().getPropertyName();
                if (field != null) return error(HttpStatus.BAD_REQUEST, INVALID_DATA, Map.of(field, INVALID_DATA), request);
            }
        }
        return error(HttpStatus.BAD_REQUEST, INVALID_DATA, Map.of(), request);
    }
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> parameter(MethodArgumentTypeMismatchException failure, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, INVALID_DATA, Map.of(failure.getName(), INVALID_DATA), request);
    }
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> forbidden(HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, FORBIDDEN, Map.of(), request);
    }
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> method(HttpServletRequest request) {
        return error(HttpStatus.METHOD_NOT_ALLOWED, "Phương thức không được hỗ trợ", Map.of(), request);
    }
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> media(HttpServletRequest request) {
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, INVALID_DATA, Map.of(), request);
    }
    /** Runs outside the service transaction, including failures during commit. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> unexpected(Exception failure, HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            switch (cause) {
                case CustomerFailure business -> {
                    return business(business, request);
                }
                case ConstraintViolationException violation when "23505".equals(violation.getSQLState()) && "uk_customers_host_identity".equals(violation.getConstraintName()) -> {
                    return error(HttpStatus.CONFLICT, IDENTITY_DUPLICATE, Map.of("identityNo", IDENTITY_DUPLICATE), request);
                }
                case ConstraintViolationException violation when "23505".equals(violation.getSQLState()) && "uk_accounts_login_name_norm".equals(violation.getConstraintName()) -> {
                    return error(HttpStatus.CONFLICT, CustomerAccountMessages.EMAIL_DUPLICATE, Map.of("email", CustomerAccountMessages.EMAIL_DUPLICATE), request);
                }
                case ObjectOptimisticLockingFailureException optimistic -> {
                    boolean customer = Customer.class.getName().equals(optimistic.getPersistentClassName());
                    return stale(customer, path, request);
                }
                case OptimisticLockException optimistic -> {
                    return stale(optimistic.getEntity() instanceof Customer, path, request);
                }
                default -> { }
            }
        }
        log.error("Customer operation failed: exceptionType={}", failure.getClass().getSimpleName());
        return error(HttpStatus.INTERNAL_SERVER_ERROR, CustomerRoutes.failureMessage(request.getMethod(), path), Map.of(), request);
    }
    private ResponseEntity<ErrorResponse> stale(boolean customer, String path, HttpServletRequest request) {
        if (CustomerRoutes.account(path)) {
            return error(HttpStatus.CONFLICT, CustomerAccountMessages.CUSTOMER_STALE, Map.of("customerVersion", CustomerAccountMessages.CUSTOMER_STALE), request);
        }
        String field = customer && CustomerRoutes.vehicle(path) ? "customerVersion" : "version";
        String message = customer || !CustomerRoutes.vehicle(path) ? STALE : VEHICLE_STALE;
        return error(HttpStatus.CONFLICT, message, Map.of(field, message), request);
    }
    private ResponseEntity<ErrorResponse> error(HttpStatus status, String message, Map<String, String> fields, HttpServletRequest request) {
        var body = new ErrorResponse();
        body.setTimestamp(Date.from(clock.instant()));
        body.setStatus(status.value());
        body.setPath(request.getRequestURI());
        body.setError(status.getReasonPhrase());
        body.setMessage(message);
        body.setFieldErrors(fields);
        return ResponseEntity.status(status).header("Cache-Control", "no-store").body(body);
    }
}
