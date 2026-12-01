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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateContractReminderSettingsRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ContractReminderSettingsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostContractSettingsService;

@RestController
@RequestMapping("/api/v1/host/settings/contract-reminders")
@PreAuthorize("hasRole('HOST')")
@RequiredArgsConstructor
public class HostContractSettingsController {
    private final HostContractSettingsService hostContractSettingsService;

    @GetMapping
    @Operation(summary = "Lấy cấu hình theo dõi và nhắc hợp đồng của Host (UC89)")
    public ApiResponse<ContractReminderSettingsResponse> get(@AuthenticationPrincipal SessionIdentity identity) {
        return new ApiResponse<>(200, "Đã tải cấu hình theo dõi và nhắc hợp đồng",
                hostContractSettingsService.getSettings(identity));
    }

    @PutMapping
    @Operation(summary = "Cập nhật cấu hình theo dõi và nhắc hợp đồng của Host (UC89)")
    public ApiResponse<ContractReminderSettingsResponse> update(
            @AuthenticationPrincipal SessionIdentity identity,
            @Valid @RequestBody UpdateContractReminderSettingsRequest request) {
        return new ApiResponse<>(200, "Cập nhật cấu hình theo dõi và nhắc hợp đồng thành công",
                hostContractSettingsService.updateSettings(identity, request));
    }

    @PostMapping("/reset")
    @Operation(summary = "Khôi phục cấu hình theo dõi và nhắc hợp đồng mặc định (UC89)")
    public ApiResponse<ContractReminderSettingsResponse> reset(@AuthenticationPrincipal SessionIdentity identity) {
        return new ApiResponse<>(200, "Đã khôi phục cấu hình theo dõi và nhắc hợp đồng mặc định",
                hostContractSettingsService.resetSettings(identity));
    }
}
