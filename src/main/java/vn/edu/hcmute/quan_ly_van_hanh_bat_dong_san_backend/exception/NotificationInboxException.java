package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class NotificationInboxException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public NotificationInboxException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static NotificationInboxException receiptNotFound() {
        return new NotificationInboxException(
            HttpStatus.NOT_FOUND,
            "NOTIFICATION_RECEIPT_NOT_FOUND",
            "Không tìm thấy thông báo trong hộp thư cá nhân của bạn."
        );
    }
}
