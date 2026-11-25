package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import java.sql.SQLException;
import java.time.Clock;
import java.util.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.FundingController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.AutomaticPaymentController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.MockBankingController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.BankHubSandboxController;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;

@RestControllerAdvice(assignableTypes={FundingController.class, AutomaticPaymentController.class, MockBankingController.class, BankHubSandboxController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor @Slf4j
public class FundingExceptionHandling {
    private final Clock clock;
    @ExceptionHandler(FundingFailure.class)
    public ResponseEntity<ErrorResponse> business(FundingFailure f,HttpServletRequest req) {
        var e=new ErrorResponse();e.setTimestamp(Date.from(clock.instant()));e.setStatus(f.getStatus().value());
        e.setPath(req.getRequestURI());e.setError(f.getStatus().getReasonPhrase());e.setMessage(f.getMessage());e.setCode(f.getCode());e.setFieldErrors(f.getFieldErrors());
        return ResponseEntity.status(f.getStatus()).cacheControl(CacheControl.noStore()).body(e);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class,MethodArgumentTypeMismatchException.class,
            MethodArgumentNotValidException.class, MissingRequestHeaderException.class})
    public ResponseEntity<ErrorResponse> invalid(Exception f,HttpServletRequest req) {
        return business(FundingFailure.invalid("body","Dữ liệu hoặc định danh không hợp lệ"),req);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> unexpected(Exception f,HttpServletRequest req) {
        boolean automaticPayment = req.getRequestURI().contains("/automatic-payment") || req.getRequestURI().contains("/uc41/");
        if(f instanceof org.springframework.dao.OptimisticLockingFailureException
                || f instanceof org.springframework.dao.PessimisticLockingFailureException
                || f instanceof jakarta.persistence.OptimisticLockException
                || f instanceof jakarta.persistence.PessimisticLockException
                || f instanceof jakarta.persistence.LockTimeoutException) return business(FundingFailure.stale(),req);
        for(Throwable c=f;c!=null;c=c.getCause()) if(c instanceof SQLException sql) {
            String message=Objects.toString(sql.getMessage(),"").toLowerCase(Locale.ROOT);
            if("23505".equals(sql.getSQLState())) {
                if (automaticPayment) return business(FundingFailure.conflict("UC41_CONFLICT","Kết nối hoặc phiên liên kết đã tồn tại."),req);
                boolean name=message.contains("uk_funding_host_name");
                var error=FundingFailure.conflict(name?"FUNDING_NAME_DUPLICATE":"FUNDING_BANK_ACCOUNT_DUPLICATE",
                        name?"Tên nguồn tiền đã tồn tại trong tài khoản của bạn":"Tài khoản ngân hàng này đã được khai báo tại một nguồn tiền khác");
                var result=business(error,req);
                assert result.getBody() != null;
                result.getBody().setFieldErrors(Map.of(name?"name":"bankDetails.accountNumber",error.getMessage()));return result;
            }
            if(message.contains("ck_funding_bank_locked")) return business(FundingFailure.conflict("FUNDING_BANK_DETAILS_LOCKED",FundingFailure.BANK_LOCKED),req);
            if(Set.of("40001","40P01","55P03").contains(Objects.toString(sql.getSQLState(),""))) return business(FundingFailure.stale(),req);
        }
        assert f != null;
        log.error("Funding operation failed: automaticPayment={}, exceptionType={}",automaticPayment,f.getClass().getSimpleName());
        if (automaticPayment) return business(new FundingFailure(HttpStatus.INTERNAL_SERVER_ERROR,
                "UC41_STORAGE_FAILURE","Không thể lưu hoặc truy xuất kết nối. Vui lòng thử lại sau."),req);
        return business(new FundingFailure(HttpStatus.INTERNAL_SERVER_ERROR,"FUNDING_STORAGE_FAILURE","Không thể lưu hoặc truy xuất dữ liệu. Vui lòng thử lại sau."),req);
    }
}
