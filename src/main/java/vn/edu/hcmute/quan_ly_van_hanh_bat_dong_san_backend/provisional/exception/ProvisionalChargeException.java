package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception;
import lombok.Getter;
import org.springframework.http.HttpStatus;
@Getter
public class ProvisionalChargeException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    public ProvisionalChargeException(HttpStatus status, String code, String message) {
        super(message); this.status = status; this.code = code;
    }
    public static ProvisionalChargeException invalidSource() {
        return new ProvisionalChargeException(HttpStatus.UNPROCESSABLE_ENTITY, "CALCULATION_OR_SOURCE_DATA_INVALID",
                "Dữ liệu nguồn ghi nhận không hợp lệ để tính toán chính xác.");
    }
    public static ProvisionalChargeException missing() {
        return new ProvisionalChargeException(HttpStatus.NOT_FOUND, "PERIOD_NOT_FOUND", "Không tìm thấy kỳ trong phạm vi được phép.");
    }
    public static ProvisionalChargeException invalidContext() {
        return new ProvisionalChargeException(HttpStatus.NOT_FOUND, "INVALID_CONTEXT_LINK",
                "Không tìm thấy thông tin kỳ hoặc liên kết dữ liệu không phù hợp.");
    }
    public static ProvisionalChargeException session() {
        return new ProvisionalChargeException(HttpStatus.UNAUTHORIZED, "INVALID_SESSION",
                "Phiên đăng nhập đã hết hạn hoặc không hợp lệ. Vui lòng đăng nhập lại.");
    }
    public static ProvisionalChargeException denied() {
        return new ProvisionalChargeException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Không có quyền truy cập chức năng này.");
    }
    public static ProvisionalChargeException sealed() {
        return new ProvisionalChargeException(HttpStatus.CONFLICT, "PERIOD_SEALED_OR_INVOICE_ISSUED",
                "Kỳ này đã chốt hoặc hóa đơn đã được phát hành. Không còn thuộc phạm vi xem tạm tính.");
    }
    public static ProvisionalChargeException stale() {
        return new ProvisionalChargeException(HttpStatus.CONFLICT, "CONTEXT_STALE_CONCURRENCY_CONFLICT",
                "Dữ liệu nguồn (chỉ số, dịch vụ, giá) đã thay đổi trong lúc xem. Vui lòng tải lại dữ liệu mới nhất.");
    }
}
