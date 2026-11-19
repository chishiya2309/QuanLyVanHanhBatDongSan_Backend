package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import java.util.Map;

@Getter
public class FundingFailure extends RuntimeException {
    public static final String BANK_LOCKED = "Nguồn tiền đã phát sinh giao dịch, không thể thay đổi thông tin tài khoản để bảo toàn lịch sử kế toán. Vui lòng tạo nguồn tiền mới nếu muốn đổi số tài khoản.";
    private final HttpStatus status;
    private final String code;
    private final Map<String, String> fieldErrors;
    public FundingFailure(HttpStatus status, String code, String message) { this(status, code, message, Map.of()); }
    protected FundingFailure(HttpStatus status, String code, String message, Map<String,String> fields) {
        super(message); this.status=status; this.code=code; this.fieldErrors=fields;
    }
    public static FundingFailure invalid(String field, String message) {
        return new FundingFailure(HttpStatus.BAD_REQUEST,"FUNDING_INVALID_DATA",message,Map.of(field,message));
    }
    public static FundingFailure conflict(String code, String message) { return new FundingFailure(HttpStatus.CONFLICT,code,message); }
    public static FundingFailure missing() { return new FundingFailure(HttpStatus.NOT_FOUND,"FUNDING_NOT_FOUND","Không tìm thấy nguồn tiền hợp lệ"); }
    public static FundingFailure stale() { return conflict("FUNDING_VERSION_STALE","Nguồn tiền đã thay đổi. Vui lòng tải lại dữ liệu."); }
}
