package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.security.access.AccessDeniedException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import java.time.Clock;
import java.util.*;

@RestControllerAdvice(assignableTypes=MeterController.class) @Order(Ordered.HIGHEST_PRECEDENCE) @RequiredArgsConstructor
public class MeterExceptionHandling {
    private final Clock clock;
    @ExceptionHandler(MeterFailure.class)
    public ResponseEntity<ErrorResponse> business(MeterFailure e,HttpServletRequest r) { return error(e.getStatus(),e.getMessage(),e.getFields(),r); }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> parse(HttpMessageNotReadableException e,HttpServletRequest r) {
        for(Throwable t=e;t!=null;t=t.getCause()) if(t instanceof MeterFailure f) return business(f,r);
        return business(MeterFailure.invalid("body"),r);
    }
    @ExceptionHandler({MethodArgumentTypeMismatchException.class,MissingServletRequestParameterException.class})
    public ResponseEntity<ErrorResponse> invalid(Exception e,HttpServletRequest r) { return business(MeterFailure.invalid("query"),r); }
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> forbidden(Exception e,HttpServletRequest r) { return error(HttpStatus.FORBIDDEN,"Không có quyền truy cập",Map.of(),r); }
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> failure(Exception e,HttpServletRequest r) {
        for(Throwable t=e;t!=null;t=t.getCause()) {
            if(t instanceof org.springframework.dao.DuplicateKeyException || t instanceof org.springframework.dao.PessimisticLockingFailureException)
                return error(HttpStatus.CONFLICT,"Dữ liệu bị trùng hoặc thay đổi đồng thời. Vui lòng tải lại",Map.of(),r);
        }
        return error(HttpStatus.INTERNAL_SERVER_ERROR,"GET".equals(r.getMethod())?"Không thể tải dữ liệu chỉ số. Vui lòng thử lại":"Không thể xác định hoàn tất lưu. Vui lòng tải lại để đối chiếu",Map.of(),r);
    }
    private ResponseEntity<ErrorResponse> error(HttpStatus status,String message,Map<String,String> fields,HttpServletRequest r) {
        var body=new ErrorResponse(); body.setTimestamp(Date.from(clock.instant())); body.setStatus(status.value());
        body.setError(status.getReasonPhrase()); body.setPath(r.getRequestURI()); body.setMessage(message); body.setFieldErrors(fields);
        return ResponseEntity.status(status).header("Cache-Control","no-store").body(body);
    }
}
