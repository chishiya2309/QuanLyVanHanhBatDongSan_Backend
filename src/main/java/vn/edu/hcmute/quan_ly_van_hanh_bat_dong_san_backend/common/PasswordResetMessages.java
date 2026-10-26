package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class PasswordResetMessages {
    public static final String ACCEPTED = "Yêu cầu đã được tiếp nhận. Nếu tài khoản đủ điều kiện và yêu cầu được xử lý thành công, bạn sẽ nhận được hướng dẫn khôi phục qua email.";
    public static final String LINK_VALID = "Liên kết khôi phục hợp lệ";
    public static final String SUCCESS = "Khôi phục mật khẩu thành công. Vui lòng đăng nhập bằng mật khẩu mới";
    public static final String EMAIL_REQUIRED = "Vui lòng nhập email";
    public static final String EMAIL_INVALID = "Email không đúng định dạng";
    public static final String LINK_INVALID = "Liên kết khôi phục không hợp lệ hoặc không còn hiệu lực. Vui lòng gửi yêu cầu khôi phục mới";
    public static final String REQUEST_INVALID = "Yêu cầu khôi phục không còn hiệu lực. Vui lòng gửi yêu cầu khôi phục mới";
    public static final String NEW_PASSWORD_REQUIRED = "Vui lòng nhập mật khẩu mới";
    public static final String CONFIRM_PASSWORD_REQUIRED = "Vui lòng nhập xác nhận mật khẩu mới";
    public static final String MIN_LENGTH = "Mật khẩu phải có tối thiểu 8 ký tự";
    public static final String MAX_BYTES = "Mật khẩu không được vượt quá 72 byte UTF-8";
    public static final String MISMATCH = "Xác nhận mật khẩu không trùng khớp";
    public static final String FAILURE = "Khôi phục mật khẩu không thành công. Vui lòng thử lại sau";
    public static final String INVALID_DATA = "Dữ liệu không hợp lệ";

    private PasswordResetMessages() {}
}
