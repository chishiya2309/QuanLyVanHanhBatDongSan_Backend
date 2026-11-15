package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import java.time.Clock;
import java.util.Date;

@Slf4j @RequiredArgsConstructor @Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages="vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.controller")
public class ProvisionalChargeExceptionHandler {
    private final Clock clock;
    @ExceptionHandler(ProvisionalChargeException.class)
    public ResponseEntity<ErrorResponse> business(ProvisionalChargeException e,HttpServletRequest request) {
        return error(e.getStatus(),e.getCode(),e.getMessage(),false,request);
    }
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> parameters(Exception e,HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST,"MISSING_CONTEXT_FIELDS","Vui lòng chọn đầy đủ phòng và kỳ cần xem tạm tính.",false,request);
    }
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> denied(Exception e,HttpServletRequest request) { return business(ProvisionalChargeException.denied(),request); }
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> failure(Exception e,HttpServletRequest request) {
        log.error("UC39 request failed: path={} exceptionType={}",request.getRequestURI(),e.getClass().getSimpleName());
        boolean reload=request.getHeader(HttpHeaders.IF_NONE_MATCH)!=null && !request.getHeader(HttpHeaders.IF_NONE_MATCH).isBlank();
        return error(HttpStatus.INTERNAL_SERVER_ERROR,reload?"RELOAD_FAILED_KEEPING_STALE":"DATA_ACCESS_ERROR",
                reload?"Chưa thể tải lại dữ liệu mới nhất. Kết quả hiển thị có thể chưa được cập nhật.":
                "Không thể tải dữ liệu tạm tính. Vui lòng thử lại sau.",reload,request);
    }
    private ResponseEntity<ErrorResponse> error(HttpStatus status,String code,String message,boolean stale,HttpServletRequest request) {
        var body=new ErrorResponse(); body.setTimestamp(Date.from(clock.instant())); body.setStatus(status.value());
        body.setPath(request.getRequestURI()); body.setError(status.getReasonPhrase()); body.setMessage(message);
        body.setCode(code); body.setIsStale(stale);
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(body);
    }
}
