package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class BuildingMessages {
    // UC11 messages
    public static final String CREATE_SUCCESS = "Tạo tòa nhà thành công";
    public static final String NO_ACTIVE_AREAS = "Chưa có khu vực đang hoạt động để tạo tòa nhà";

    public static final String AREA_REQUIRED = "Vui lòng chọn khu vực";
    public static final String NAME_REQUIRED = "Vui lòng nhập tên tòa nhà";
    public static final String ADDRESS_REQUIRED = "Vui lòng nhập địa chỉ tòa nhà";

    public static final String AREA_NOT_FOUND_OR_FORBIDDEN = "Khu vực không hợp lệ hoặc bạn không có quyền quản lý";
    public static final String AREA_INACTIVE = "Khu vực đã ngừng hoạt động. Vui lòng chọn khu vực khác";

    public static final String PACKAGE_LIMIT_EXCEEDED = "Gói sử dụng hiện tại không cho phép tạo thêm tòa nhà";
    public static final String PACKAGE_CHECK_FAILED = "Không thể kiểm tra giới hạn gói. Vui lòng thử lại sau";
    public static final String LOAD_AREAS_FAILED = "Không thể tải danh sách khu vực. Vui lòng thử lại sau";
    public static final String CREATE_FAILED = "Tạo tòa nhà không thành công. Vui lòng thử lại sau";

    public static final String SESSION_INVALID = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại";
    public static final String FORBIDDEN = "Bạn không có quyền thực hiện chức năng này";

    // UC12 messages
    public static final String BUILDING_NOT_FOUND_OR_FORBIDDEN = "Tòa nhà không tồn tại hoặc không còn khả dụng";
    public static final String UPDATE_SUCCESS = "Cập nhật thông tin tòa nhà thành công";
    public static final String CHANGE_AREA_SUCCESS = "Thay đổi khu vực tòa nhà thành công";
    public static final String DEACTIVATE_SUCCESS = "Ngừng hoạt động tòa nhà thành công";
    public static final String REACTIVATE_SUCCESS = "Kích hoạt tòa nhà thành công";

    public static final String TARGET_AREA_REQUIRED = "Vui lòng chọn khu vực trực thuộc";
    public static final String TARGET_AREA_UNAVAILABLE = "Khu vực được chọn không khả dụng";
    public static final String SAME_AREA = "Tòa nhà đang thuộc khu vực được chọn";
    public static final String ALREADY_DEACTIVATED = "Tòa nhà đã ngừng hoạt động";
    public static final String ALREADY_ACTIVE = "Tòa nhà đang hoạt động";
    public static final String OPERATION_FAILED = "Không thể hoàn tất thao tác. Vui lòng thử lại sau";

    private BuildingMessages() {
    }
}
