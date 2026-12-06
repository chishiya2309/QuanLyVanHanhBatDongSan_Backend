package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class InvoiceDispatchException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public InvoiceDispatchException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static InvoiceDispatchException notFound() {
        return new InvoiceDispatchException(
            HttpStatus.NOT_FOUND,
            "INVOICE_NOT_FOUND",
            "Không tìm thấy hóa đơn yêu cầu."
        );
    }

    public static InvoiceDispatchException forbidden() {
        return new InvoiceDispatchException(
            HttpStatus.FORBIDDEN,
            "FORBIDDEN",
            "Bạn không có quyền thao tác trên hóa đơn này."
        );
    }

    public static InvoiceDispatchException notIssued() {
        return new InvoiceDispatchException(
            HttpStatus.CONFLICT,
            "INVOICE_NOT_ISSUED",
            "Hóa đơn đang ở trạng thái bản nháp. Vui lòng phát hành hóa đơn chính thức (UC50) trước khi gửi cho khách thuê."
        );
    }

    public static InvoiceDispatchException noContactChannel() {
        return new InvoiceDispatchException(
            HttpStatus.BAD_REQUEST,
            "NOTIFICATION_NO_CONTACT_DESTINATION",
            "Khách thuê chưa có tài khoản ứng dụng hoặc địa chỉ email nhận thông báo. Vui lòng cập nhật thông tin liên hệ của khách thuê hoặc xuất tệp PDF (UC53) để gửi trực tiếp"
        );
    }

    public static InvoiceDispatchException rateLimited() {
        return new InvoiceDispatchException(
            HttpStatus.TOO_MANY_REQUESTS,
            "INVOICE_SEND_RATE_LIMITED",
            "Vui lòng đợi tối thiểu 30 giây trước khi gửi lại hóa đơn này"
        );
    }

    public static InvoiceDispatchException channelRequired() {
        return new InvoiceDispatchException(
            HttpStatus.BAD_REQUEST,
            "NOTIFICATION_CHANNEL_REQUIRED",
            "Vui lòng chọn ít nhất một kênh gửi thông báo."
        );
    }

    public static InvoiceDispatchException channelUnavailable(String detail) {
        return new InvoiceDispatchException(
            HttpStatus.BAD_REQUEST,
            "NOTIFICATION_CHANNEL_UNAVAILABLE",
            detail
        );
    }

    public static InvoiceDispatchException paidResendConfirmationRequired() {
        return new InvoiceDispatchException(
            HttpStatus.CONFLICT,
            "PAID_INVOICE_RESEND_CONFIRMATION_REQUIRED",
            "Hóa đơn này đã thanh toán đầy đủ. Bạn có muốn gửi lại thông tin hóa đơn để khách đối chiếu không?"
        );
    }

    public static InvoiceDispatchException invalidCustomMessage(String detail) {
        return new InvoiceDispatchException(
            HttpStatus.BAD_REQUEST,
            "INVALID_CUSTOM_MESSAGE",
            detail
        );
    }
}
