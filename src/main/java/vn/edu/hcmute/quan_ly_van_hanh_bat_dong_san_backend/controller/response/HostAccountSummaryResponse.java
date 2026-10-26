package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record HostAccountSummaryResponse(
        @Schema(description = "ID của Account, không phải ID hồ sơ Host") UUID accountId,
        @Schema(description = "Email đăng nhập từ Account.loginName") String loginEmail,
        String businessName,
        AccountStatus status,
        Instant createdAt) {}
