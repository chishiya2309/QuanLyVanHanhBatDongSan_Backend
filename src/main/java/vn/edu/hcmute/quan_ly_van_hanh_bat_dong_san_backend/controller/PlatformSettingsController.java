package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.SettingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdatePlatformSettingRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PlatformSettingResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PlatformService;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/platform-settings")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class PlatformSettingsController {
    private final PlatformService platformService;

    @GetMapping
    @Operation(summary = "Tra cứu và lọc danh sách tham số cấu hình nền tảng (UC92)")
    public ApiResponse<List<PlatformSettingResponse>> list(
            @AuthenticationPrincipal SessionIdentity identity,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) SettingType type) {
        return new ApiResponse<>(200, "Đã tải danh sách tham số cấu hình nền tảng",
                platformService.listSettings(identity, keyword, type));
    }

    @PutMapping("/{key:[a-zA-Z0-9._-]+}")
    @Operation(summary = "Cập nhật giá trị một tham số cấu hình nền tảng (UC92)")
    public ApiResponse<PlatformSettingResponse> update(
            @AuthenticationPrincipal SessionIdentity identity,
            @PathVariable("key") String key,
            @Valid @RequestBody UpdatePlatformSettingRequest request) {
        return new ApiResponse<>(200, "Cập nhật tham số cấu hình nền tảng thành công",
                platformService.updateSetting(identity, key, request.value()));
    }

    @PostMapping("/{key:[a-zA-Z0-9._-]+}/reset")
    @Operation(summary = "Khôi phục giá trị gốc của một tham số cấu hình nền tảng (UC92)")
    public ApiResponse<PlatformSettingResponse> reset(
            @AuthenticationPrincipal SessionIdentity identity,
            @PathVariable("key") String key) {
        return new ApiResponse<>(200, "Đã khôi phục giá trị mặc định của tham số cấu hình",
                platformService.resetSetting(identity, key));
    }
}
