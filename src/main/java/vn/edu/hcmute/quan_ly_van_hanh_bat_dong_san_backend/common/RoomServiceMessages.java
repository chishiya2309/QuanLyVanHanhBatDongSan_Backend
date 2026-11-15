package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class RoomServiceMessages {
    public static final String GET_SUCCESS = "Lấy cấu hình dịch vụ của phòng thành công";
    public static final String EMPTY = "Phòng chưa có dịch vụ";
    public static final String AVAILABLE = "Lấy dịch vụ có thể thêm thành công";
    public static final String NONE_AVAILABLE = "Không có dịch vụ phù hợp để thêm cho phòng";
    public static final String ADD_SUCCESS = "Thêm dịch vụ riêng thành công";
    public static final String SAVE_SUCCESS = "Cấu hình dịch vụ đã được lưu. Thay đổi giữa kỳ áp dụng từ chu kỳ kế tiếp";
    public static final String SAME_STATUS = "Dịch vụ đã ở trạng thái được yêu cầu";
    public static final String GET_FAILURE = "Không thể tải cấu hình dịch vụ. Vui lòng thử lại";
    public static final String SAVE_FAILURE = "Không thể lưu cấu hình dịch vụ. Vui lòng thử lại";
    public static final String NOT_FOUND = "Không thể truy cập đối tượng được yêu cầu";
    public static final String DUPLICATE = "Dịch vụ đã tồn tại tại phòng. Vui lòng tải lại danh sách";
    public static final String INELIGIBLE = "Dịch vụ chưa đủ điều kiện áp dụng";
    public static final String PRIVATE_ONLY = "Chỉ hỗ trợ bật/tắt dịch vụ riêng tại phòng";
    public static final String STALE = "Dữ liệu đã thay đổi. Vui lòng tải lại";
    public static final String HISTORY = "Dữ liệu cấu hình chưa đầy đủ hoặc không nhất quán";
    public static final String PRICE_INVALID = "Vui lòng nhập đơn giá VND không âm và không có phần lẻ";
    public static final String SERVICE_REQUIRED = "Vui lòng chọn dịch vụ";
    public static boolean matches(String path) { return path.matches("/api/v1/rooms/[^/]+/services(?:/.*)?"); }
    private RoomServiceMessages() {}
}
