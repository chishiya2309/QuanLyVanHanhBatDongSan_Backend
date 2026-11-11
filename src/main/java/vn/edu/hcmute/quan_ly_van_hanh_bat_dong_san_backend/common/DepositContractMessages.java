package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class DepositContractMessages {

    private DepositContractMessages() {
    }

    public static final String SESSION_INVALID = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại";
    public static final String FORBIDDEN = "Bạn không có quyền thực hiện chức năng này";
    public static final String CUSTOMER_ROOM_REQUIRED = "Vui lòng chọn khách thuê đại diện và phòng đặt cọc";
    public static final String DEPOSIT_AMOUNT_INVALID = "Số tiền cọc phải lớn hơn 0";
    public static final String MOVE_IN_DATE_INVALID = "Ngày dự kiến nhận phòng không được trước ngày đặt cọc";
    public static final String RESERVED_FROM_REQUIRED = "Vui lòng nhập ngày đặt cọc";
    public static final String MOVE_IN_DATE_REQUIRED = "Vui lòng nhập ngày dự kiến nhận phòng";
    public static final String ROOM_NOT_VACANT = "Phòng đã được giữ chỗ hoặc đang được sử dụng, vui lòng chọn phòng khác";
    public static final String NEW_ROOM_NOT_VACANT = "Phòng mới được chọn không còn trống, vui lòng chọn phòng khác";
    public static final String CONTRACT_NOT_FOUND = "Hợp đồng đặt cọc không tồn tại hoặc không thuộc quyền quản lý";
    public static final String CONTRACT_CANNOT_EDIT = "Hợp đồng đặt cọc đã được chuyển sang hợp đồng thuê hoặc đã bị hủy, không thể chỉnh sửa";
    public static final String CUSTOMER_NOT_FOUND = "Khách thuê không tồn tại hoặc không thuộc quyền quản lý";
    public static final String ROOM_NOT_FOUND = "Phòng không tồn tại hoặc không thuộc quyền quản lý";
    public static final String SYNC_ROOM_STATE_ERROR = "Có lỗi xảy ra trong quá trình đồng bộ trạng thái phòng, vui lòng thử lại sau";
    public static final String CREATE_SUCCESS = "Tạo hợp đồng đặt cọc thành công";
    public static final String UPDATE_SUCCESS = "Cập nhật hợp đồng đặt cọc thành công";
    public static final String UPDATE_AND_CHANGE_ROOM_SUCCESS = "Cập nhật hợp đồng đặt cọc và đổi phòng thành công";
    public static final String GET_DETAIL_SUCCESS = "Tải thông tin hợp đồng đặt cọc thành công";
    public static final String GET_LIST_SUCCESS = "Tải danh sách hợp đồng đặt cọc thành công";
    public static final String GET_AVAILABLE_ROOMS_SUCCESS = "Tải danh sách phòng khả dụng thành công";
    public static final String GET_AVAILABLE_CUSTOMERS_SUCCESS = "Tải danh sách khách thuê thành công";
    public static final String CANCEL_REASON_REQUIRED = "Vui lòng nhập lý do hủy đặt cọc";
    public static final String CONTRACT_ALREADY_CONVERTED = "Hợp đồng đặt cọc đã được chuyển thành hợp đồng thuê chính thức, không thể hủy đặt cọc";
    public static final String CONTRACT_ALREADY_CANCELLED = "Hợp đồng đặt cọc này đã bị hủy trước đó";
    public static final String CANCEL_SUCCESS = "Hủy hợp đồng đặt cọc thành công, phòng đã chuyển về trạng thái Đang trống";
    public static final String CANCEL_DRAFT_SUCCESS = "Hủy hợp đồng đặt cọc thành công";
}

