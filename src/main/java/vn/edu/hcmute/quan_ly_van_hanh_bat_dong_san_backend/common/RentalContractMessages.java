package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class RentalContractMessages {

    private RentalContractMessages() {
    }

    public static final String SESSION_INVALID = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại";
    public static final String FORBIDDEN = "Bạn không có quyền thực hiện chức năng này";
    public static final String CUSTOMER_ROOM_REQUIRED = "Vui lòng chọn khách thuê đại diện và phòng thuê";
    public static final String START_DATE_REQUIRED = "Ngày bắt đầu thuê không được để trống";
    public static final String END_DATE_REQUIRED = "Ngày kết thúc thuê không được để trống";
    public static final String END_DATE_MUST_BE_AFTER_START_DATE = "Ngày kết thúc thuê phải sau ngày bắt đầu thuê";
    public static final String RENT_REQUIRED = "Giá thuê phòng hàng tháng phải lớn hơn 0";
    public static final String RENT_MAX_EXCEEDED = "Giá thuê hàng tháng không được vượt quá 999.999.999.999 VNĐ";
    public static final String DEPOSIT_REQUIRED_MANDATORY = "Tiền cọc cam kết không được để trống";
    public static final String DEPOSIT_REQUIRED_NON_NEGATIVE = "Tiền cọc cam kết không được âm";
    public static final String DEPOSIT_MAX_EXCEEDED = "Tiền cọc cam kết không được vượt quá 999.999.999.999 VNĐ";
    public static final String CYCLE_MONTHS_INVALID = "Chu kỳ thanh toán phải là số nguyên từ 1 đến 60 tháng";
    public static final String BILLING_ANCHOR_INVALID = "Ngày chốt chu kỳ thanh toán phải từ ngày 1 đến ngày 31";
    public static final String BILLING_CYCLE_LOCKED_BY_INVOICE = "Không thể thay đổi chu kỳ thanh toán hoặc ngày chốt hóa đơn vì kỳ hiện tại/kỳ tới đã được lập hóa đơn";
    public static final String ROOM_NOT_VACANT = "Phòng đã có người thuê hoặc giữ chỗ, vui lòng chọn phòng khác";
    public static final String DEPOSIT_MUST_BE_RESERVED = "Hợp đồng đặt cọc phải ở trạng thái Đang giữ chỗ (RESERVED) để chuyển thành hợp đồng thuê";
    public static final String CONTRACT_ALREADY_CONVERTED = "Hợp đồng đặt cọc này đã được chuyển thành hợp đồng thuê trước đó, không thể chuyển đổi lại";
    public static final String CONTRACT_ALREADY_CANCELLED = "Hợp đồng đặt cọc này đã bị hủy, không thể chuyển thành hợp đồng thuê";
    public static final String DEPOSIT_NOT_FOUND = "Hợp đồng đặt cọc không tồn tại hoặc không thuộc quyền quản lý";
    public static final String CONTRACT_NOT_FOUND = "Hợp đồng thuê không tồn tại hoặc không thuộc quyền quản lý";
    public static final String CONTRACT_TERMINATED = "Hợp đồng thuê đã thanh lý, không thể chỉnh sửa thông tin";
    public static final String CONTRACT_CANNOT_EDIT = "Chỉ có thể chỉnh sửa hợp đồng thuê ở trạng thái Đang hiệu lực (ACTIVE) hoặc Nháp (DRAFT)";
    public static final String CREATE_SUCCESS = "Tạo hợp đồng thuê thành công";
    public static final String CONVERT_SUCCESS = "Chuyển hợp đồng đặt cọc thành hợp đồng thuê thành công";
    public static final String UPDATE_DRAFT_SUCCESS = "Cập nhật hợp đồng thuê nháp thành công";
    public static final String UPDATE_ACTIVE_SUCCESS = "Cập nhật thông tin hợp đồng thuê thành công";
    public static final String GET_LIST_SUCCESS = "Tải danh sách hợp đồng thuê thành công";
    public static final String GET_DETAIL_SUCCESS = "Tải thông tin hợp đồng thuê thành công";
    public static final String GET_EXPIRING_SUCCESS = "Tải danh sách hợp đồng sắp hết hạn thành công";
    public static final String DATE_RANGE_INVALID = "Ngày bắt đầu không được lớn hơn ngày kết thúc";
    public static final String GET_AVAILABLE_ROOMS_SUCCESS = "Tải danh sách phòng khả dụng thành công";
    public static final String GET_AVAILABLE_CUSTOMERS_SUCCESS = "Tải danh sách khách thuê thành công";
    public static final String SYNC_ROOM_STATE_ERROR = "Có lỗi xảy ra trong quá trình đồng bộ trạng thái phòng, vui lòng thử lại sau";
    public static final String EXTEND_SUCCESS = "Gia hạn hợp đồng thuê thành công";
    public static final String EXTEND_REASON_REQUIRED = "Vui lòng nhập lý do gia hạn hợp đồng";
    public static final String EXTEND_END_DATE_INVALID = "Ngày kết thúc mới phải sau ngày kết thúc hiện tại của hợp đồng";
    public static final String EXTEND_TERMINATED_CONTRACT = "Hợp đồng thuê đã thanh lý, không thể gia hạn. Vui lòng lập hợp đồng mới nếu khách có nhu cầu thuê tiếp";
    public static final String ROOM_CONFLICT_IN_EXTENSION = "Không thể gia hạn: Phòng đã có lịch giữ chỗ/thuê trong khoảng thời gian gia hạn mới. Vui lòng kiểm tra lại lịch phòng";
    public static final String GET_AMENDMENTS_SUCCESS = "Tải danh sách phụ lục gia hạn thành công";
    public static final String TRANSFER_ROOM_SUCCESS = "Chuyển phòng thuê thành công";
    public static final String TRANSFER_ROOM_REQUIRED = "Vui lòng chọn phòng mới cần chuyển đến";
    public static final String TRANSFER_DATE_REQUIRED = "Vui lòng chọn ngày chuyển phòng";
    public static final String RENT_INVALID = "Giá thuê phòng mới phải lớn hơn 0";
    public static final String ROOM_NOT_FOUND = "Phòng mới không tồn tại hoặc không thuộc quyền quản lý";
    public static final String TRANSFER_TERMINATED_CONTRACT = "Hợp đồng thuê đã thanh lý, không thể chuyển phòng. Vui lòng lập hợp đồng mới nếu khách có nhu cầu thuê tiếp";
    public static final String TRANSFER_SAME_ROOM = "Phòng mới được chọn phải khác với phòng hiện tại đang thuê";
    public static final String TRANSFER_DATE_OUT_OF_RANGE = "Ngày chuyển phòng phải nằm trong thời hạn hiệu lực của hợp đồng thuê";
    public static final String ROOM_CONFLICT_IN_TRANSFER = "Phòng mới được chọn đã có lịch giữ chỗ/thuê trong khoảng thời gian hiệu lực của hợp đồng. Vui lòng chọn phòng khác";
    public static final String TRANSFER_AVAILABLE_ROOMS_SUCCESS = "Tải danh sách phòng khả dụng để chuyển thành công";

    // UC31: Thanh lý hợp đồng thuê
    public static final String TERMINATE_SUCCESS = "Thanh lý hợp đồng thuê thành công";
    public static final String GET_TERMINATION_RECORD_SUCCESS = "Lấy thông tin biên bản thanh lý thành công";
    public static final String TERMINATE_ALREADY_TERMINATED = "Hợp đồng thuê đã được thanh lý trước đó";
    public static final String TERMINATE_REASON_REQUIRED = "Vui lòng nhập lý do thanh lý hợp đồng";
    public static final String TERMINATE_ENDED_AT_REQUIRED = "Vui lòng chọn ngày kết thúc thực tế";
    public static final String TERMINATE_ENDED_AT_INVALID = "Ngày kết thúc không hợp lệ (phải từ ngày nhận phòng đến hiện tại)";
    public static final String DEDUCTION_AMOUNT_INVALID = "Số tiền khấu trừ hoặc công nợ không được âm";
    public static final String DEBT_MAX_EXCEEDED = "Công nợ tồn đọng không được vượt quá 999.999.999.999 VNĐ";
    public static final String DEDUCTION_MAX_EXCEEDED = "Chi phí khấu trừ không được vượt quá 999.999.999.999 VNĐ";
    public static final String DEDUCTION_REASON_REQUIRED = "Vui lòng nhập diễn giải lý do khấu trừ khi có phát sinh chi phí bồi thường";
    public static final String TERMINATION_RECORD_NOT_FOUND = "Không tìm thấy biên bản thanh lý của hợp đồng này";

    // UC32 & UC33: Bàn giao nhận phòng & trả phòng
    public static final String HANDOVER_ALREADY_CONFIRMED = "Lượt ở này đã có biên bản bàn giao được xác nhận";
    public static final String HANDOVER_LOCKED_CANNOT_EDIT = "Biên bản bàn giao đã xác nhận khóa, không thể chỉnh sửa";
    public static final String HANDOVER_ROOM_CONDITION_REQUIRED = "Vui lòng nhập mô tả hiện trạng phòng khi xác nhận bàn giao";
    public static final String HANDOVER_ASSETS_INCOMPLETE = "Vui lòng đánh giá tình trạng cho toàn bộ tài sản trong phòng";
    public static final String HANDOVER_METER_INDEX_INVALID = "Chỉ số công tơ dịch vụ không được âm";
    public static final String HANDOVER_FINAL_METER_LESS_THAN_INITIAL = "Chỉ số chốt trả phòng không được nhỏ hơn chỉ số ban đầu";
    public static final String HANDOVER_OCCURRED_AT_INVALID = "Thời điểm trả phòng không hợp lệ";
    public static final String HANDOVER_NOT_FOUND = "Không tìm thấy biên bản bàn giao";
    public static final String GET_HANDOVER_TEMPLATE_SUCCESS = "Tải dữ liệu mẫu biên bản bàn giao thành công";
    public static final String CREATE_HANDOVER_SUCCESS = "Ghi nhận biên bản bàn giao thành công";
    public static final String UPDATE_HANDOVER_SUCCESS = "Cập nhật biên bản bàn giao thành công";
    public static final String CONFIRM_HANDOVER_SUCCESS = "Xác nhận biên bản bàn giao thành công";
    public static final String GET_HANDOVERS_SUCCESS = "Tải danh sách biên bản bàn giao thành công";
    public static final String GET_HANDOVER_DETAIL_SUCCESS = "Tải chi tiết biên bản bàn giao thành công";
}
