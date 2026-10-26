package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record HostAccountDetailResponse(
        @Schema(description = "ID của Account, không phải ID hồ sơ Host") UUID accountId,
        @Schema(description = "Email đăng nhập từ Account.loginName") String loginEmail,
        String businessName,
        AccountStatus status,
        Instant createdAt,
        String officeAddress,
        String businessPhone,
        @Schema(description = "Email kinh doanh từ Host.businessEmail, độc lập với email đăng nhập") String businessEmail,
        @Schema(description = "URL logo hiện có hoặc URL ký tạm thời; không chứa object key trong trường riêng") String logoUrl) {
    @Override public String toString() { return "HostAccountDetailResponse[accountId=" + accountId + "]"; }
}
