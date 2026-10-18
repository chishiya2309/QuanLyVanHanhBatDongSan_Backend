package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.SUCCESS;

@Schema(description = "Kết quả đăng ký Host, không chứa dữ liệu tài khoản hoặc mật khẩu")
public final class HostRegistrationResponse extends ApiResponse<Void> {
    public HostRegistrationResponse() {
        super(201, SUCCESS, null);
    }
}
