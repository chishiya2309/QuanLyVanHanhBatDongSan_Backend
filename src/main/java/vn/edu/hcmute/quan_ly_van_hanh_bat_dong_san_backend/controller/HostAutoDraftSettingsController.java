package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostAutoDraftSettingsService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostAutoDraftSettingsService.AutoDraftSettingsResponse;

@RestController
@RequestMapping("/api/v1/host/settings/auto-draft")
@PreAuthorize("hasRole('HOST')")
@RequiredArgsConstructor
public class HostAutoDraftSettingsController {

    private final HostAutoDraftSettingsService settingsService;

    @GetMapping
    @Operation(summary = "Xem cấu hình tự động lập hóa đơn nháp của Host")
    public ApiResponse<AutoDraftSettingsResponse> get(@AuthenticationPrincipal SessionIdentity identity) {
        return new ApiResponse<>(200, "Đã tải cấu hình tự động lập hóa đơn nháp.", settingsService.getSettings(identity));
    }

    @PutMapping
    @Operation(summary = "Bật/tắt cấu hình tự động lập hóa đơn nháp khi đến kỳ của Host")
    public ApiResponse<AutoDraftSettingsResponse> update(
            @AuthenticationPrincipal SessionIdentity identity,
            @Valid @RequestBody UpdateAutoDraftRequest request
    ) {
        return new ApiResponse<>(
                200,
                "Đã cập nhật cấu hình tự động lập hóa đơn nháp.",
                settingsService.updateSettings(identity, request.autoDraftEnabled())
        );
    }

    public record UpdateAutoDraftRequest(@NotNull Boolean autoDraftEnabled) {}
}
