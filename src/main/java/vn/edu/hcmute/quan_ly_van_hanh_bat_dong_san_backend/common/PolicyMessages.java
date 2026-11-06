package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class PolicyMessages {
    public static final String GET_SUCCESS = "Lấy chính sách dịch vụ thành công";
    public static final String SAVE_SUCCESS = "Thiết lập chính sách dịch vụ thành công";
    public static final String GET_FAILURE = "Không thể tải chính sách dịch vụ";
    public static final String SAVE_FAILURE = "Thiết lập chính sách dịch vụ không thành công";
    public static final String STALE = "Chính sách dịch vụ đã thay đổi. Vui lòng tải lại dữ liệu";
    public static final String METHOD_LOCKED = "Dịch vụ đã phát sinh sử dụng hoặc hóa đơn. Vui lòng tạo dịch vụ mới để thay đổi phương pháp tính";
    public static final String PRORATE_NOT_FIXED = "Chính sách ngày lẻ chỉ áp dụng cho dịch vụ Cố định";
    public static final String INACTIVE = "Vui lòng bật dịch vụ trước khi tạo cấu hình áp dụng mới";
    public static final String PRICE_REQUIRED = "Vui lòng thiết lập đơn giá danh mục trước";
    public static final String TIME_CONFLICT = "Không thể lưu chính sách tại thời điểm được xác định";
    public static final String BUILDING_NOT_FOUND = "Không thể truy cập tòa nhà được yêu cầu";
    public static final String ROOM_SERVICE_NOT_FOUND = "Không thể truy cập cấu hình dịch vụ phòng được yêu cầu";
    private PolicyMessages() {}
}
