package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class RegistrationMessages {
    public static final String SUCCESS = "Đăng ký tài khoản Host thành công";
    public static final String FAILURE = "Đăng ký không thành công. Vui lòng thử lại sau";
    public static final String INVALID = "Thông tin đăng ký không hợp lệ";
    public static final String DUPLICATE = "Thông tin đăng ký đã tồn tại";
    public static final String FULL_NAME_REQUIRED = "Vui lòng nhập họ và tên";
    public static final String EMAIL_REQUIRED = "Vui lòng nhập email";
    public static final String PHONE_REQUIRED = "Vui lòng nhập số điện thoại";
    public static final String PASSWORD_REQUIRED = "Vui lòng nhập mật khẩu";
    public static final String CONFIRM_PASSWORD_REQUIRED = "Vui lòng nhập xác nhận mật khẩu";
    public static final String INVALID_EMAIL = "Email không đúng định dạng";
    public static final String INVALID_PHONE = "Số điện thoại không hợp lệ";
    public static final String SHORT_PASSWORD = "Mật khẩu phải có tối thiểu 8 ký tự";
    public static final String PASSWORD_MISMATCH = "Xác nhận mật khẩu không trùng khớp";
    public static final String DUPLICATE_EMAIL = "Email đã được đăng ký";
    public static final String DUPLICATE_PHONE = "Số điện thoại đã được đăng ký";
    public static final String LONG_PASSWORD = "Mật khẩu không được vượt quá 72 byte UTF-8";

    private RegistrationMessages() {
    }
}
