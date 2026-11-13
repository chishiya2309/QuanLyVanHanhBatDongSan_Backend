package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class RentalContractMessages {

    private RentalContractMessages() {
    }

    public static final String SESSION_INVALID = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại";
    public static final String FORBIDDEN = "Bạn không có quyền thực hiện chức năng này";
    public static final String START_DATE_REQUIRED = "Ngày bắt đầu thuê không được để trống";
    public static final String END_DATE_REQUIRED = "Ngày kết thúc thuê không được để trống";
    public static final String END_DATE_MUST_BE_AFTER_START_DATE = "Ngày kết thúc thuê phải sau ngày bắt đầu thuê";
    public static final String RENT_REQUIRED = "Giá thuê phòng hàng tháng phải lớn hơn 0";
    public static final String CYCLE_MONTHS_INVALID = "Chu kỳ thanh toán phải từ 1 tháng trở lên";
    public static final String BILLING_ANCHOR_INVALID = "Ngày chốt chu kỳ thanh toán phải từ ngày 1 đến ngày 31";
    public static final String DEPOSIT_MUST_BE_RESERVED = "Hợp đồng đặt cọc phải ở trạng thái Đang giữ chỗ (RESERVED) để chuyển thành hợp đồng thuê";
    public static final String CONTRACT_ALREADY_CONVERTED = "Hợp đồng đặt cọc này đã được chuyển thành hợp đồng thuê trước đó, không thể chuyển đổi lại";
    public static final String CONTRACT_ALREADY_CANCELLED = "Hợp đồng đặt cọc này đã bị hủy, không thể chuyển thành hợp đồng thuê";
    public static final String DEPOSIT_NOT_FOUND = "Hợp đồng đặt cọc không tồn tại hoặc không thuộc quyền quản lý";
    public static final String CONTRACT_NOT_FOUND = "Hợp đồng thuê không tồn tại hoặc không thuộc quyền quản lý";
    public static final String CONVERT_SUCCESS = "Chuyển hợp đồng đặt cọc thành hợp đồng thuê thành công";
    public static final String SYNC_ROOM_STATE_ERROR = "Có lỗi xảy ra trong quá trình đồng bộ trạng thái phòng, vui lòng thử lại sau";
}
