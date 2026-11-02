package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class AssetMessages {
    public static final String LIST_SUCCESS = "Lấy danh sách tài sản thành công";
    public static final String DETAIL_SUCCESS = "Lấy thông tin tài sản thành công";
    public static final String CREATE_SUCCESS = "Thêm tài sản thành công";
    public static final String UPDATE_SUCCESS = "Cập nhật tài sản thành công";
    public static final String CONDITION_SUCCESS = "Ghi nhận tình trạng tài sản thành công";
    public static final String SESSION_INVALID = "Phiên đăng nhập không hợp lệ. Vui lòng đăng nhập lại";
    public static final String FORBIDDEN = "Bạn không có quyền thực hiện chức năng này";
    public static final String NOT_FOUND = "Không thể truy cập tài sản được yêu cầu";
    public static final String INVALID_DATA = "Dữ liệu không hợp lệ";
    public static final String NAME_REQUIRED = "Vui lòng nhập tên tài sản";
    public static final String NAME_TOO_LONG = "Tên tài sản không được vượt quá 255 ký tự";
    public static final String VALUE_INVALID = "Vui lòng nhập giá trị tài sản hợp lệ";
    public static final String CONDITION_INVALID = "Vui lòng chọn tình trạng tài sản hợp lệ";
    public static final String NOTE_TOO_LONG = "Ghi chú không được vượt quá 2000 ký tự";
    public static final String PAGE_INVALID = "Trang phải là số nguyên không âm";
    public static final String SIZE_INVALID = "Kích thước trang phải từ 1 đến 100";
    public static final String QUERY_TOO_LONG = "Từ khóa không được vượt quá 200 ký tự";
    public static final String LIST_FAILURE = "Không thể tải danh sách tài sản. Vui lòng thử lại sau";
    public static final String DETAIL_FAILURE = "Không thể tải thông tin tài sản. Vui lòng thử lại sau";
    public static final String SAVE_FAILURE = "Không thể hoàn tất thao tác. Vui lòng thử lại sau";
    public static final String ASSIGN_SUCCESS = "Gán tài sản vào phòng thành công";
    public static final String TRANSFER_SUCCESS = "Chuyển tài sản thành công";
    public static final String HISTORY_SUCCESS = "Lấy lịch sử tài sản thành công";
    public static final String ASSIGN_FAILURE = "Gán tài sản không thành công";
    public static final String TRANSFER_FAILURE = "Chuyển tài sản không thành công";
    public static final String HISTORY_FAILURE = "Không thể tải lịch sử tài sản";
    public static final String ROOM_NOT_FOUND = "Không thể truy cập phòng được yêu cầu";
    public static final String ROOM_REQUIRED = "Vui lòng chọn phòng đích";
    public static final String SOURCE_REQUIRED = "Vui lòng xác định vị trí nguồn của tài sản";
    public static final String SAME_ROOM = "Tài sản đang được bố trí tại phòng đã chọn. Vui lòng chọn phòng khác";
    public static final String ALREADY_PLACED = "Vị trí tài sản đã thay đổi. Vui lòng tải lại dữ liệu";
    public static final String SOURCE_CHANGED = "Dữ liệu bố trí đã thay đổi. Vui lòng tải lại dữ liệu";
    public static final String PLACEMENT_TIME_INVALID = "Không thể thực hiện bố trí tại thời điểm được xác định";

    private AssetMessages() {}
}
