package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.usage;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;

import java.time.Clock;
import java.util.Date;
import java.util.Map;

@RestControllerAdvice(assignableTypes = UsageController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class UsageExceptionHandling {
    private final Clock clock;

    @ExceptionHandler(UsageFailure.class)
    public ResponseEntity<ErrorResponse> handleBusiness(UsageFailure e, HttpServletRequest r) {
        return error(e.getStatus(), e.getMessage(), e.getFields(), r);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleParse(HttpMessageNotReadableException e, HttpServletRequest r) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof UsageFailure f) return handleBusiness(f, r);
        }
        return error(HttpStatus.BAD_REQUEST, "Dữ liệu yêu cầu không hợp lệ hoặc sai định dạng", Map.of(), r);
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<ErrorResponse> handleInvalidParams(Exception e, HttpServletRequest r) {
        return error(HttpStatus.BAD_REQUEST, "Tham số đường dẫn hoặc query không hợp lệ", Map.of(), r);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleForbidden(Exception e, HttpServletRequest r) {
        return error(HttpStatus.FORBIDDEN, "Không có quyền truy cập chức năng này", Map.of(), r);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneral(Exception e, HttpServletRequest r) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof org.springframework.dao.DuplicateKeyException || t instanceof org.springframework.dao.PessimisticLockingFailureException) {
                return error(HttpStatus.CONFLICT, "Dữ liệu bị trùng hoặc đang được xử lý đồng thời bởi thao tác khác. Vui lòng thử lại sau.", Map.of(), r);
            }
        }
        String msg = "GET".equalsIgnoreCase(r.getMethod())
            ? "Không thể tải dữ liệu bối cảnh kỳ và dịch vụ. Vui lòng thử lại sau."
            : "Không thể hoàn tất việc lưu dữ liệu. Vui lòng tải lại bối cảnh để kiểm tra.";
        return error(HttpStatus.INTERNAL_SERVER_ERROR, msg, Map.of(), r);
    }

    private ResponseEntity<ErrorResponse> error(HttpStatus status, String message, Map<String, String> fields, HttpServletRequest r) {
        var body = new ErrorResponse();
        body.setTimestamp(Date.from(clock.instant()));
        body.setStatus(status.value());
        body.setError(status.getReasonPhrase());
        body.setPath(r.getRequestURI());
        body.setMessage(message);
        body.setFieldErrors(fields != null ? fields : Map.of());
        return ResponseEntity.status(status).header("Cache-Control", "no-store").body(body);
    }
}
