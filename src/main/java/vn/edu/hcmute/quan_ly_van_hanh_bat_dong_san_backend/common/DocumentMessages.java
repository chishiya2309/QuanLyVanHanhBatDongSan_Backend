package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public class DocumentMessages {
    public static final String SESSION_INVALID = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn";
    public static final String FORBIDDEN = "Bạn không có quyền thực hiện chức năng này";
    public static final String TEMPLATE_NOT_FOUND = "Không tìm thấy mẫu tài liệu yêu cầu";
    public static final String TEMPLATE_FILE_INVALID_FORMAT = "Định dạng tệp không được hỗ trợ (chỉ chấp nhận .docx hoặc .pdf)";
    public static final String TEMPLATE_FILE_TOO_LARGE = "Dung lượng tệp vượt quá giới hạn tối đa 10MB";
    public static final String TEMPLATE_FILE_CORRUPTED = "Tệp mẫu bị lỗi cấu trúc hoặc không thể trích xuất biến";
    public static final String TEMPLATE_NAME_OR_TYPE_REQUIRED = "Tên mẫu và loại mẫu không được để trống";
    public static final String TEMPLATE_TYPE_CANNOT_CHANGE_USED = "Mẫu tài liệu này đã từng được sử dụng để xuất tài liệu trong quá khứ, không thể thay đổi loại mẫu";
    public static final String TEMPLATE_INACTIVE_CANNOT_SET_DEFAULT = "Không thể đặt mẫu đã ngừng hoạt động làm mặc định";
    public static final String TEMPLATE_DEFAULT_CANNOT_DEACTIVATE = "Không thể ngừng sử dụng mẫu đang là mặc định duy nhất. Vui lòng đặt mẫu khác làm mặc định trước";
    public static final String TEMPLATE_DEFAULT_NOT_FOUND = "Chưa cấu hình mẫu tài liệu mặc định cho loại chứng từ này";
}
