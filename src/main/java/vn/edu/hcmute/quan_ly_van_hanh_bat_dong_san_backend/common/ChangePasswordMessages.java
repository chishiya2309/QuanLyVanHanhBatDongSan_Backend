package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class ChangePasswordMessages {
    public static final String CURRENT_PASSWORD_REQUIRED = "Vui lòng nhập mật khẩu hiện tại";
    public static final String NEW_PASSWORD_REQUIRED = "Vui lòng nhập mật khẩu mới";
    public static final String CONFIRM_PASSWORD_REQUIRED = "Vui lòng nhập xác nhận mật khẩu mới";
    public static final String SESSION_INVALID = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại";
    public static final String ACCOUNT_NOT_ALLOWED = "Tài khoản không được phép thực hiện chức năng Đổi mật khẩu";
    public static final String CURRENT_PASSWORD_INCORRECT = "Mật khẩu hiện tại không chính xác";
    public static final String NEW_PASSWORD_MIN_LENGTH = "Mật khẩu phải có tối thiểu 8 ký tự";
    public static final String NEW_PASSWORD_MAX_BYTES = "Mật khẩu không được vượt quá 72 byte UTF-8";
    public static final String CONFIRM_PASSWORD_MISMATCH = "Xác nhận mật khẩu không trùng khớp";
    public static final String CHANGE_PASSWORD_FAILURE = "Đổi mật khẩu không thành công. Vui lòng thử lại sau";
    public static final String SUCCESS = "Đổi mật khẩu thành công. Vui lòng đăng nhập lại bằng mật khẩu mới";
    public static final String INVALID_DATA = "Dữ liệu đổi mật khẩu không hợp lệ";

    private ChangePasswordMessages() {}
}
