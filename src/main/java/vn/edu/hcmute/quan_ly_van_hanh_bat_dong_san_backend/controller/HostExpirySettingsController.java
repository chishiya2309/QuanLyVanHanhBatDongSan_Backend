package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiryThresholdResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostExpirySettingsService;

@RestController
@RequestMapping("/api/v1/host/settings/expiry-threshold")
@PreAuthorize("hasRole('HOST')")
@RequiredArgsConstructor
public class HostExpirySettingsController {
    private final HostExpirySettingsService settings;

    @GetMapping
    @Operation(summary = "Xem ngưỡng theo dõi hợp đồng của Host")
    public ApiResponse<ExpiryThresholdResponse> get(@AuthenticationPrincipal SessionIdentity identity) {
        return new ApiResponse<>(200, "Đã tải ngưỡng theo dõi.", settings.get(identity));
    }

    @PutMapping
    @Operation(summary = "Cập nhật ngưỡng theo dõi hợp đồng của Host", requestBody =
            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(schema = @Schema(implementation = ThresholdInput.class))))
    public ApiResponse<ExpiryThresholdResponse> update(@AuthenticationPrincipal SessionIdentity identity,
                                                       @RequestBody JsonNode body) {
        JsonNode days = body == null ? null : body.get("expiryThresholdDays");
        if (days == null || !days.isIntegralNumber() || !days.canConvertToInt()) {
            throw new BadRequestException("Ngưỡng theo dõi phải là số nguyên từ 1 đến 365.");
        }
        return new ApiResponse<>(200, "Đã cập nhật ngưỡng theo dõi.", settings.update(identity, days.intValue()));
    }

    record ThresholdInput(@Schema(minimum = "1", maximum = "365", example = "60",
            requiredMode = Schema.RequiredMode.REQUIRED) int expiryThresholdDays) {}
}
