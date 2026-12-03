package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

public final class DashboardMessages {

    private DashboardMessages() {}

    public static final String SESSION_INVALID =
            "Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại";
    public static final String FORBIDDEN =
            "Bạn không có quyền thực hiện chức năng này";

    public static final String MISSING_FROM_DATE =
            "Vui lòng chọn ngày bắt đầu";
    public static final String MISSING_TO_DATE =
            "Vui lòng chọn ngày kết thúc";
    public static final String INVALID_DATE_ORDER =
            "Ngày bắt đầu không được sau ngày kết thúc";
    public static final String TO_DATE_IN_FUTURE =
            "Ngày kết thúc không được vượt quá ngày hiện tại";
    public static final String RANGE_TOO_LONG =
            "Khoảng thời gian lọc tối đa là 24 tháng. Vui lòng thu hẹp khoảng thời gian";
    public static final String INVALID_DATE_FORMAT =
            "Định dạng ngày không hợp lệ. Vui lòng sử dụng yyyy-MM-dd";
    public static final String INVALID_PRESET =
            "Khoảng thời gian nhanh không hợp lệ";
    public static final String INVALID_SCOPE =
            "Khu vực hoặc tòa nhà không hợp lệ hoặc bạn không có quyền truy cập";
    public static final String BUILDING_NOT_IN_AREA =
            "Tòa nhà không thuộc khu vực được chọn";

    public static final String KPI_LOAD_ERROR =
            "Không thể tải dữ liệu Dashboard. Vui lòng thử lại sau";
    public static final String CHART_LOAD_ERROR =
            "Không thể tải biểu đồ thống kê. Vui lòng thử lại sau";
    public static final String INSUFFICIENT_HISTORY =
            "Không đủ dữ liệu lịch sử để cung cấp chỉ số tại mốc đã chọn";

    public static final String INACTIVE_LABEL = "Đã ngừng hoạt động";
    public static final String LOADED_FILTER_OPTIONS = "Đã tải bộ lọc Dashboard.";
    public static final String LOADED_SUMMARY = "Đã tải dữ liệu tổng quan Dashboard.";
    public static final String LOADED_CHARTS = "Đã tải biểu đồ thống kê Dashboard.";
}
