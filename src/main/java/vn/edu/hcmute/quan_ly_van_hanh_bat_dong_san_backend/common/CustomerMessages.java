package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class CustomerMessages {
    public static final String SESSION_INVALID = "Phiên đăng nhập không hợp lệ. Vui lòng đăng nhập lại";
    public static final String FORBIDDEN = "Bạn không có quyền thực hiện chức năng này";
    public static final String INVALID_DATA = "Dữ liệu không hợp lệ";
    public static final String NOT_FOUND = "Không thể truy cập Customer được yêu cầu";
    public static final String VEHICLE_NOT_FOUND = "Không thể truy cập phương tiện được yêu cầu";
    public static final String IDENTITY_DUPLICATE = "Giấy tờ đã được sử dụng bởi Customer khác trong phạm vi quản lý";
    public static final String STALE = "Hồ sơ Customer đã thay đổi. Vui lòng tải lại dữ liệu";
    public static final String VEHICLE_STALE = "Thông tin phương tiện đã thay đổi. Vui lòng tải lại dữ liệu";
    public static final String LIST_SUCCESS = "Lấy danh sách Customer thành công";
    public static final String DETAIL_SUCCESS = "Lấy thông tin Customer thành công";
    public static final String CREATE_SUCCESS = "Thêm Customer thành công";
    public static final String UPDATE_SUCCESS = "Cập nhật Customer thành công";
    public static final String VEHICLES_SUCCESS = "Lấy danh sách phương tiện thành công";
    public static final String VEHICLE_SUCCESS = "Lấy thông tin phương tiện thành công";
    public static final String VEHICLE_CREATE_SUCCESS = "Thêm phương tiện thành công";
    public static final String VEHICLE_UPDATE_SUCCESS = "Cập nhật phương tiện thành công";
    public static final String LIST_FAILURE = "Không thể tải danh sách Customer";
    public static final String DETAIL_FAILURE = "Không thể tải thông tin Customer";
    public static final String CREATE_FAILURE = "Thêm Customer không thành công";
    public static final String UPDATE_FAILURE = "Cập nhật Customer không thành công";
    public static final String VEHICLES_FAILURE = "Không thể tải danh sách phương tiện";
    public static final String VEHICLE_FAILURE = "Không thể tải thông tin phương tiện";
    public static final String VEHICLE_CREATE_FAILURE = "Thêm phương tiện không thành công";
    public static final String VEHICLE_UPDATE_FAILURE = "Cập nhật phương tiện không thành công";
    private CustomerMessages() {}
}
