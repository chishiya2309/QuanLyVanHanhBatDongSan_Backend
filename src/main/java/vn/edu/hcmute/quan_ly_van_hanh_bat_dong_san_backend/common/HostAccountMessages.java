package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class HostAccountMessages {
    private HostAccountMessages() {}

    public static final String LIST_SUCCESS = "Lấy danh sách tài khoản Host thành công";
    public static final String EMPTY_LIST = "Chưa có tài khoản Host";
    public static final String DETAIL_SUCCESS = "Lấy thông tin chi tiết Host thành công";
    public static final String LOCK_SUCCESS = "Khóa tài khoản Host thành công";
    public static final String UNLOCK_SUCCESS = "Mở khóa tài khoản Host thành công";
    public static final String SESSION_INVALID = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại";
    public static final String FORBIDDEN = "Bạn không có quyền thực hiện chức năng này";
    public static final String INVALID_DATA = "Dữ liệu không hợp lệ";
    public static final String NOT_FOUND = "Không tìm thấy tài khoản Host";
    public static final String WRONG_ROLE = "Tài khoản được chọn không thuộc đối tượng quản lý của chức năng này";
    public static final String PROFILE_MISSING = "Không thể xác định hồ sơ Host liên kết với tài khoản";
    public static final String ALREADY_LOCKED = "Tài khoản Host đã bị khóa";
    public static final String ALREADY_ACTIVE = "Tài khoản Host đang hoạt động";
    public static final String LIST_FAILURE = "Không thể tải danh sách tài khoản Host. Vui lòng thử lại sau";
    public static final String DETAIL_FAILURE = "Không thể tải thông tin chi tiết Host. Vui lòng thử lại sau";
    public static final String LOCK_FAILURE = "Khóa tài khoản Host không thành công. Vui lòng thử lại sau";
    public static final String UNLOCK_FAILURE = "Mở khóa tài khoản Host không thành công. Vui lòng thử lại sau";
}
