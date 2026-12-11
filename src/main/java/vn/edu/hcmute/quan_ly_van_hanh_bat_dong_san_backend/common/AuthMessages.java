package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class AuthMessages {
    public static final String LOGIN_REQUIRED = "Vui lòng nhập email hoặc số điện thoại";
    public static final String PASSWORD_REQUIRED = "Vui lòng nhập mật khẩu";
    public static final String INVALID_PAYLOAD = "Thông tin đăng nhập chưa hợp lệ. Vui lòng kiểm tra lại";
    public static final String INVALID_CREDENTIALS = "Email/số điện thoại hoặc mật khẩu chưa chính xác. Vui lòng kiểm tra lại";
    public static final String LOCKED = "Tài khoản của bạn đang bị khóa. Vui lòng liên hệ chủ nhà hoặc quản trị viên để được hỗ trợ";
    public static final String PROFILE_MISSING = "Tài khoản chưa được thiết lập hồ sơ truy cập. Vui lòng liên hệ quản trị viên";
    public static final String LOGIN_SUCCESS = "Đăng nhập thành công";
    public static final String LOGOUT_SUCCESS = "Đăng xuất thành công";
    public static final String LOGOUT_FAILURE = "Đăng xuất không thành công. Vui lòng thử lại sau";
    public static final String LOGIN_FAILURE = "Đăng nhập không thành công. Vui lòng thử lại sau";
    public static final String GOOGLE_FAILURE = "Không thể đăng nhập bằng Google lúc này. Vui lòng thử lại sau";
    public static final String GOOGLE_CONFLICT = "Tài khoản Google này đã được liên kết với một tài khoản khác";
    public static final String PENDING_EXPIRED = "Phiên đăng nhập Google đã hết hạn. Vui lòng chọn Tiếp tục với Google để thử lại";
    public static final String GOOGLE_EMAIL_UNSUPPORTED = "Vui lòng chọn Gmail hoặc Google Workspace đã xác minh, hoặc đăng nhập bằng email/số điện thoại và mật khẩu";
    public static final String GOOGLE_FLOW_CHANGED = "Phiên đăng nhập Google đã thay đổi. Vui lòng chọn Tiếp tục với Google để thử lại";
    public static final String GOOGLE_RESTART = "Thông tin liên kết Google đã thay đổi. Vui lòng chọn Tiếp tục với Google để thử lại";
    public static final String GOOGLE_PASSWORD_UNCHANGED = "Mật khẩu mới phải khác mật khẩu hiện tại";
    public static final String SESSION_INVALID = "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại";
    public static final String TOKEN_REUSED = "Phiên đăng nhập đã hết hiệu lực vì lý do bảo mật. Vui lòng đăng nhập lại";
    public static final String ACCESS_DENIED = "Bạn không có quyền truy cập mục này";
    public static final String CSRF_INVALID = "Phiên làm việc của trang đã hết hạn. Vui lòng tải lại trang hoặc thử lại";

    private AuthMessages() {}
}
