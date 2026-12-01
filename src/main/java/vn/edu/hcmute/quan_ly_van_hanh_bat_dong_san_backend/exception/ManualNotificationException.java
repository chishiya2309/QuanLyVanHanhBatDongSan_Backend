package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class ManualNotificationException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public ManualNotificationException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static ManualNotificationException targetNotFound() {
        return new ManualNotificationException(
            HttpStatus.NOT_FOUND,
            "NOTIFICATION_TARGET_NOT_FOUND",
            "Không tìm thấy đối tượng nhận thông báo trong phạm vi quản lý của bạn."
        );
    }

    public static ManualNotificationException recipientsEmpty() {
        return new ManualNotificationException(
            HttpStatus.BAD_REQUEST,
            "NOTIFICATION_RECIPIENTS_EMPTY",
            "Không tìm thấy khách thuê nào đang hoạt động trong phạm vi đã chọn"
        );
    }

    public static ManualNotificationException contentInvalid(String message) {
        return new ManualNotificationException(
            HttpStatus.BAD_REQUEST,
            "NOTIFICATION_CONTENT_INVALID",
            message
        );
    }
}
