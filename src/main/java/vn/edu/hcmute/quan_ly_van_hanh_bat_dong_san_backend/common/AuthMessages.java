package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class AuthMessages {
    public static final String LOGIN_REQUIRED = "Vui lòng nhập tên đăng nhập";
    public static final String PASSWORD_REQUIRED = "Vui lòng nhập mật khẩu";
    public static final String INVALID_PAYLOAD = "Thông tin đăng nhập không hợp lệ";
    public static final String INVALID_CREDENTIALS = "Tên đăng nhập hoặc mật khẩu không chính xác";
    public static final String LOCKED = "Tài khoản đã bị khóa";
    public static final String PROFILE_MISSING = "Tài khoản chưa được cấu hình hồ sơ truy cập";
    public static final String LOGIN_SUCCESS = "Đăng nhập thành công";
    public static final String LOGOUT_SUCCESS = "Đăng xuất thành công";
    public static final String LOGOUT_FAILURE = "Đăng xuất không thành công. Vui lòng thử lại sau";
    public static final String LOGIN_FAILURE = "Đăng nhập không thành công. Vui lòng thử lại sau";
    public static final String GOOGLE_FAILURE = "Không thể đăng nhập bằng Google. Vui lòng thử lại sau";
    public static final String GOOGLE_CONFLICT = "Không thể liên kết tài khoản Google này";
    public static final String PENDING_EXPIRED = "Yêu cầu đăng nhập Google đã hết hạn hoặc đã được sử dụng. Vui lòng tiếp tục lại với Google";
    public static final String GOOGLE_EMAIL_UNSUPPORTED = "Vui lòng chọn Gmail hoặc Google Workspace đã xác minh, hoặc đăng nhập bằng email và mật khẩu";
    public static final String GOOGLE_FLOW_CHANGED = "Yêu cầu Google đã thay đổi. Vui lòng tiếp tục lại với Google";
    public static final String GOOGLE_RESTART = "Email hoặc liên kết đã thay đổi. Vui lòng tiếp tục lại với Google";
    public static final String GOOGLE_PASSWORD_UNCHANGED = "Mật khẩu mới phải khác mật khẩu hiện tại";
    public static final String SESSION_INVALID = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn";
    public static final String TOKEN_REUSED = "Phiên đăng nhập đã bị thu hồi. Vui lòng đăng nhập lại";
    public static final String ACCESS_DENIED = "Bạn không có quyền truy cập tài nguyên này";
    public static final String CSRF_INVALID = "CSRF token bị thiếu hoặc không hợp lệ. Vui lòng lấy token mới và thử lại";

    private AuthMessages() {}
}
