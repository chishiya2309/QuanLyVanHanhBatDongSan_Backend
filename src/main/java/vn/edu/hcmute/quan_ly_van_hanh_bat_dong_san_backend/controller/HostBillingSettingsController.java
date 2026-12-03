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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateHostBillingSettingsRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostBillingSettingsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ProratePreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostBillingSettingsService;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1/host/settings/billing")
@PreAuthorize("hasRole('HOST')")
@RequiredArgsConstructor
public class HostBillingSettingsController {
    private final HostBillingSettingsService hostBillingSettingsService;

    @GetMapping
    @Operation(summary = "Lấy cấu hình lập hóa đơn và tính ngày lẻ của Host (UC90)")
    public ApiResponse<HostBillingSettingsResponse> get(@AuthenticationPrincipal SessionIdentity identity) {
        return new ApiResponse<>(200, "Đã tải cấu hình hóa đơn và tính ngày lẻ",
                hostBillingSettingsService.getSettings(identity));
    }

    @PutMapping
    @Operation(summary = "Cập nhật cấu hình lập hóa đơn và tính ngày lẻ của Host (UC90)")
    public ApiResponse<HostBillingSettingsResponse> update(
            @AuthenticationPrincipal SessionIdentity identity,
            @Valid @RequestBody UpdateHostBillingSettingsRequest request) {
        return new ApiResponse<>(200, "Cập nhật cấu hình hóa đơn thành công",
                hostBillingSettingsService.updateSettings(identity, request));
    }

    @GetMapping("/prorate-preview")
    @Operation(summary = "Xem ví dụ đối chiếu tính tiền phòng ngày lẻ (UC90)")
    public ApiResponse<ProratePreviewResponse> previewProrate(
            @AuthenticationPrincipal SessionIdentity identity,
            @RequestParam(defaultValue = "3000000") BigDecimal monthlyRent,
            @RequestParam(defaultValue = "10") int stayedDays,
            @RequestParam(defaultValue = "2026") int year,
            @RequestParam(defaultValue = "2") int month) {
        return new ApiResponse<>(200, "Đã tính ví dụ đối chiếu ngày lẻ",
                hostBillingSettingsService.previewProrate(identity, monthlyRent, stayedDays, year, month));
    }

    @PostMapping("/reset")
    @Operation(summary = "Khôi phục cấu hình lập hóa đơn mặc định (UC90)")
    public ApiResponse<HostBillingSettingsResponse> reset(@AuthenticationPrincipal SessionIdentity identity) {
        return new ApiResponse<>(200, "Đã khôi phục cấu hình hóa đơn mặc định",
                hostBillingSettingsService.resetSettings(identity));
    }
}
