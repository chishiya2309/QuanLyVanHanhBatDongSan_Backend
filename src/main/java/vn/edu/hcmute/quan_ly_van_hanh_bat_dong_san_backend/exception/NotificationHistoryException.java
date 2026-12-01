package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class NotificationHistoryException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public NotificationHistoryException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static NotificationHistoryException notFound() {
        return new NotificationHistoryException(
            HttpStatus.NOT_FOUND,
            "NOTIFICATION_NOT_FOUND",
            "Không tìm thấy thông báo hoặc lượt gửi thuộc phạm vi quản lý của bạn."
        );
    }

    public static NotificationHistoryException notRetryable() {
        return new NotificationHistoryException(
            HttpStatus.CONFLICT,
            "DELIVERY_ATTEMPT_NOT_RETRYABLE",
            "Chỉ có thể gửi lại các lượt gửi Email đang ở trạng thái thất bại."
        );
    }

    public static NotificationHistoryException invalidDateRange() {
        return new NotificationHistoryException(
            HttpStatus.BAD_REQUEST,
            "INVALID_DATE_RANGE",
            "Ngày bắt đầu không được lớn hơn ngày kết thúc."
        );
    }
}
