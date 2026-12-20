package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class CustomerAccountMessages {
    public static final String SESSION_INVALID = "Phiên đăng nhập không hợp lệ. Vui lòng đăng nhập lại";
    public static final String FORBIDDEN = "Bạn không có quyền thực hiện chức năng này";
    public static final String INVALID_DATA = "Dữ liệu không hợp lệ";
    public static final String NOT_FOUND = "Không thể truy cập Customer được yêu cầu";

    public static final String EMAIL_REQUIRED = "Vui lòng nhập số điện thoại hoặc email đăng nhập";
    public static final String PASSWORD_REQUIRED = "Vui lòng nhập mật khẩu ban đầu";
    public static final String CONFIRM_PASSWORD_REQUIRED = "Vui lòng nhập xác nhận mật khẩu";
    public static final String EMAIL_INVALID_FORMAT = "Vui lòng nhập số điện thoại Việt Nam hợp lệ (10 số) hoặc email đúng định dạng";
    public static final String PASSWORD_TOO_SHORT = "Mật khẩu phải có tối thiểu 8 ký tự";
    public static final String PASSWORD_TOO_LONG = "Mật khẩu không được vượt quá 72 byte UTF-8";
    public static final String PASSWORD_CONFIRMATION_MISMATCH = "Xác nhận mật khẩu không trùng khớp";

    public static final String ALREADY_HAS_ACCOUNT = "Khách thuê này đã được cấp tài khoản";
    public static final String EMAIL_DUPLICATE = "Email đăng nhập này đã được sử dụng trong hệ thống. Vui lòng chọn email khác";
    public static final String PHONE_DUPLICATE = "Số điện thoại này đã được dùng cho một tài khoản khác trong hệ thống. Vui lòng dùng Email hoặc số điện thoại khác";
    public static final String CUSTOMER_STALE = "Hồ sơ khách thuê vừa được cập nhật, vui lòng tải lại";
    public static final String NO_ACCOUNT = "Khách thuê chưa được cấp tài khoản";
    public static final String ALREADY_LOCKED = "Tài khoản khách thuê đã bị khóa";
    public static final String ALREADY_ACTIVE = "Tài khoản khách thuê đang hoạt động";
    public static final String WRONG_ROLE = "Lỗi hệ thống khi xử lý tài khoản";

    public static final String DETAIL_SUCCESS = "Lấy thông tin tài khoản khách thuê thành công";
    public static final String PROVISION_SUCCESS = "Cấp tài khoản cho khách thuê thành công";
    public static final String LOCK_SUCCESS = "Khóa tài khoản khách thuê thành công";
    public static final String UNLOCK_SUCCESS = "Mở khóa tài khoản khách thuê thành công";
    public static final String RESET_PASSWORD_SUCCESS = "Đặt lại mật khẩu tài khoản khách thuê thành công";

    public static final String DETAIL_FAILURE = "Không thể tải thông tin tài khoản. Vui lòng thử lại sau";
    public static final String PROVISION_FAILURE = "Cấp tài khoản không thành công. Vui lòng thử lại sau";
    public static final String LOCK_FAILURE = "Khóa tài khoản không thành công. Vui lòng thử lại sau";
    public static final String UNLOCK_FAILURE = "Mở khóa tài khoản không thành công. Vui lòng thử lại sau";
    public static final String RESET_PASSWORD_FAILURE = "Đặt lại mật khẩu không thành công. Vui lòng thử lại sau";

    private CustomerAccountMessages() {}
}
