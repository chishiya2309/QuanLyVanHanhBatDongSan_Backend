package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class PropertyMessages {

    // Tiền điều kiện & Xác thực quyền (Ngoại lệ 2c, 2d, 4c, 4d)
    public static final String SESSION_INVALID = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại";
    public static final String FORBIDDEN = "Bạn không có quyền thực hiện chức năng này";
    public static final String BUILDING_REQUIRED = "Vui lòng chọn tòa nhà";
    public static final String BUILDING_NOT_FOUND_OR_FORBIDDEN = "Tòa nhà không tồn tại hoặc không còn khả dụng";

    // Quản lý tầng (Floors)
    public static final String FLOOR_NAME_REQUIRED = "Vui lòng nhập tên tầng";
    public static final String FLOOR_LEVEL_REQUIRED = "Vui lòng nhập cấp tầng.";
    public static final String FLOOR_LEVEL_INTEGER = "Cấp tầng phải là số nguyên.";
    public static final String FLOOR_LEVEL_RANGE = "Cấp tầng ngoài phạm vi cho phép.";
    public static final String FLOOR_LEVEL_DUPLICATE = "Cấp tầng đã tồn tại trong tòa nhà này";
    public static final String FLOOR_VERSION_CONFLICT = "Tầng đã được cập nhật ở nơi khác. Hãy tải thông tin mới nhất trước khi lưu.";
    public static final String FLOOR_LEVEL_CHANGED = "Cấp tầng đã thay đổi. Hãy kiểm tra lại vị trí phòng.";
    public static final String FLOOR_INVALID = "Tầng được chọn không hợp lệ";
    public static final String FLOOR_CREATE_SUCCESS = "Thêm tầng thành công";
    public static final String FLOOR_UPDATE_SUCCESS = "Cập nhật tầng thành công";
    public static final String FLOOR_CREATE_FAILED = "Thêm tầng không thành công. Vui lòng thử lại sau";
    public static final String FLOOR_UPDATE_FAILED = "Cập nhật tầng không thành công. Vui lòng thử lại sau";
    public static final String LOAD_FLOORS_FAILED = "Không thể tải danh sách tầng. Vui lòng thử lại sau";

    // Quản lý phòng (Rooms)
    public static final String ROOM_FLOOR_REQUIRED = "Vui lòng chọn tầng";
    public static final String ROOM_CODE_REQUIRED = "Vui lòng nhập mã phòng";
    public static final String ROOM_NAME_REQUIRED = "Vui lòng nhập tên phòng";
    public static final String ROOM_AREA_REQUIRED = "Vui lòng nhập diện tích";
    public static final String ROOM_AREA_MIN = "Diện tích phải lớn hơn 0";
    public static final String ROOM_RENT_REQUIRED = "Vui lòng nhập giá thuê mặc định";
    public static final String ROOM_RENT_MIN = "Giá thuê mặc định không được âm";
    public static final String ROOM_DEPOSIT_REQUIRED = "Vui lòng nhập tiền cọc mặc định";
    public static final String ROOM_DEPOSIT_MIN = "Tiền cọc mặc định không được âm";
    public static final String ROOM_CODE_DUPLICATE = "Mã phòng đã tồn tại trong tầng này";
    public static final String ROOM_PACKAGE_LIMIT_EXCEEDED = "Gói sử dụng hiện tại không cho phép tạo thêm phòng";
    public static final String ROOM_PACKAGE_CHECK_FAILED = "Không thể kiểm tra giới hạn gói. Vui lòng thử lại sau";
    public static final String ROOM_CREATE_SUCCESS = "Thêm phòng thành công";
    public static final String ROOM_CREATE_FAILED = "Thêm phòng không thành công. Vui lòng thử lại sau";
    public static final String LOAD_ROOMS_FAILED = "Không thể tải danh sách phòng. Vui lòng thử lại sau";

    // UC14 bổ sung
    public static final String ROOM_NOT_FOUND_OR_FORBIDDEN = "Phòng không tồn tại hoặc không còn khả dụng";
    public static final String ROOM_HIERARCHY_INVALID = "Quan hệ phòng - tầng - tòa nhà không hợp lệ";
    public static final String ROOM_UPDATE_SUCCESS = "Cập nhật phòng thành công";
    public static final String ROOM_UPDATE_FAILED = "Cập nhật phòng không thành công. Vui lòng thử lại sau";
    public static final String ROOM_RESTRICTED_EDIT_CONFLICT = "Phòng đang có lượt thuê hoặc giữ chỗ còn hiệu lực; chỉ được cập nhật giá thuê và tiền cọc mặc định";
    public static final String ROOM_DISALLOWED_FIELD_CHANGE = "Thông tin không được phép thay đổi trong chức năng này";

    // UC15 bổ sung
    public static final String FILTER_CONDITION_INVALID = "Điều kiện lọc không hợp lệ";
    public static final String FILTER_STATUS_INVALID = "Trạng thái lọc không hợp lệ. Vui lòng chọn lại trạng thái";
    public static final String NO_MATCHING_ROOMS = "Không tìm thấy phòng phù hợp";
    public static final String ROOM_SEARCH_SUCCESS = "Tra cứu danh sách phòng thành công";
    public static final String BUILDING_OVERVIEW_SUCCESS = "Tải tổng quan phòng theo tầng thành công";
    public static final String ROOM_DETAIL_LOAD_SUCCESS = "Tải thông tin chi tiết phòng thành công";
    public static final String ROOM_HISTORY_LOAD_SUCCESS = "Tải lịch sử phòng thành công";
    public static final String CANNOT_LOAD_ROOMS = "Không thể tải danh sách phòng. Vui lòng thử lại";
    public static final String CANNOT_LOAD_OVERVIEW = "Không thể tải tổng quan phòng theo tầng";
    public static final String CANNOT_LOAD_ROOM_DETAIL = "Không thể tải thông tin chi tiết phòng";
    public static final String CANNOT_LOAD_ROOM_HISTORY = "Không thể tải lịch sử phòng. Vui lòng thử lại";

    // Ngoại lệ đồng thời
    public static final String DATA_CONCURRENT_CONFLICT = "Dữ liệu đã thay đổi. Vui lòng tải lại và thử lại";

    private PropertyMessages() {
    }
}
