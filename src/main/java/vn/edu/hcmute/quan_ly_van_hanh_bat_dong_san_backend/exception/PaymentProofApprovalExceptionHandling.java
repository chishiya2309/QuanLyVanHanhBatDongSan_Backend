package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.HostPaymentProofController;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice(assignableTypes = HostPaymentProofController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class PaymentProofApprovalExceptionHandling {

    @ExceptionHandler(FundingFailure.class)
    public ResponseEntity<ErrorResponse> handleBusinessFailure(FundingFailure failure, HttpServletRequest request) {
        ErrorResponse response = baseError(failure.getStatus(), failure.getCode(), failure.getMessage(), request);
        response.setFieldErrors(failure.getFieldErrors());
        return ResponseEntity.status(failure.getStatus())
                .cacheControl(CacheControl.noStore())
                .body(response);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        String firstMessage = fieldErrors.isEmpty()
                ? "Dữ liệu yêu cầu không hợp lệ."
                : fieldErrors.values().iterator().next();
        ErrorResponse response = baseError(HttpStatus.BAD_REQUEST, "INVALID_INPUT", firstMessage, request);
        response.setFieldErrors(fieldErrors);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .cacheControl(CacheControl.noStore())
                .body(response);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> handleBadRequest(Exception ex, HttpServletRequest request) {
        ErrorResponse response = baseError(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "Dữ liệu hoặc định danh không hợp lệ.", request);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .cacheControl(CacheControl.noStore())
                .body(response);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        ErrorResponse response = baseError(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Bạn không có quyền thực hiện thao tác này.", request);
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .cacheControl(CacheControl.noStore())
                .body(response);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("UC46 unexpected system error at {}", request.getRequestURI(), ex);
        ErrorResponse response = baseError(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "SYSTEM_ERROR",
                "Không thể xử lý lúc này do lỗi hệ thống. Vui lòng thử lại sau",
                request
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .cacheControl(CacheControl.noStore())
                .body(response);
    }

    private ErrorResponse baseError(HttpStatus status, String code, String message, HttpServletRequest request) {
        ErrorResponse error = new ErrorResponse();
        error.setTimestamp(new Date());
        error.setStatus(status.value());
        error.setError(status.getReasonPhrase());
        error.setCode(code);
        error.setMessage(message);
        error.setPath(request.getRequestURI());
        return error;
    }
}
