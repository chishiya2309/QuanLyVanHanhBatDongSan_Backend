package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import org.springframework.http.HttpStatus;
import java.util.Map;

public final class PaymentPolicyFailure extends FundingFailure {
    public static final String METHODS_REQUIRED = "Mỗi phòng phải cho phép ít nhất một phương thức thanh toán (Tiền mặt hoặc Chuyển khoản). Không thể tắt đồng thời cả hai phương thức.";
    public static final String DEFAULT_REQUIRED = "Vui lòng chọn nguồn tiền mặc định tương ứng với phương thức thanh toán đã kích hoạt.";
    public static final String INACTIVE = "Nguồn tiền được chọn đang ngừng hoạt động. Vui lòng chọn một nguồn tiền đang hoạt động hoặc kích hoạt lại nguồn tiền trước khi gán cho phòng.";
    public static final String TARGETS_REQUIRED = "Vui lòng chọn ít nhất một phòng để áp dụng cấu hình thanh toán.";

    private PaymentPolicyFailure(HttpStatus status, String code, String message, Map<String,String> fields) {
        super(status, code, message, fields);
    }
    public static PaymentPolicyFailure invalid(String field, String message) {
        return new PaymentPolicyFailure(HttpStatus.BAD_REQUEST, "PAYMENT_POLICY_INVALID_DATA", message, Map.of(field, message));
    }
    public static PaymentPolicyFailure stale() {
        return new PaymentPolicyFailure(HttpStatus.CONFLICT, "PAYMENT_POLICY_VERSION_STALE",
                "Cấu hình thanh toán đã thay đổi. Vui lòng tải lại dữ liệu.", Map.of());
    }
    public static PaymentPolicyFailure missingRoom() {
        return new PaymentPolicyFailure(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "Không tìm thấy phòng trong phạm vi quản lý.", Map.of());
    }
}
