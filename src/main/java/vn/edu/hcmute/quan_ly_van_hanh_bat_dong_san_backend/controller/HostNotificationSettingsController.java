package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateHostNotificationSettingsRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostNotificationSettingsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostNotificationSettingsService;

@RestController
@RequestMapping("/api/v1/host/settings/notifications")
@PreAuthorize("hasRole('HOST')")
@RequiredArgsConstructor
public class HostNotificationSettingsController {
    private final HostNotificationSettingsService hostNotificationSettingsService;

    @GetMapping
    @Operation(summary = "Lấy cấu hình thông báo và kênh email của Host (UC91)")
    public ApiResponse<HostNotificationSettingsResponse> get(@AuthenticationPrincipal SessionIdentity identity) {
        return new ApiResponse<>(200, "Đã tải cấu hình thông báo và kênh email",
                hostNotificationSettingsService.getSettings(identity));
    }

    @PutMapping
    @Operation(summary = "Cập nhật cấu hình thông báo và kênh email của Host (UC91)")
    public ApiResponse<HostNotificationSettingsResponse> update(
            @AuthenticationPrincipal SessionIdentity identity,
            @Valid @RequestBody UpdateHostNotificationSettingsRequest request) {
        return new ApiResponse<>(200, "Cập nhật cấu hình thông báo và kênh email thành công",
                hostNotificationSettingsService.updateSettings(identity, request));
    }

    @PostMapping("/reset")
    @Operation(summary = "Khôi phục cấu hình thông báo và kênh email mặc định (UC91)")
    public ApiResponse<HostNotificationSettingsResponse> reset(@AuthenticationPrincipal SessionIdentity identity) {
        return new ApiResponse<>(200, "Đã khôi phục cấu hình thông báo và kênh email mặc định",
                hostNotificationSettingsService.resetSettings(identity));
    }
}
