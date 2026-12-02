package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateHostBrandRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostBrandResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostLogoUploadResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostBrandSettingsService;

@RestController
@RequestMapping("/api/v1/host/settings/brand")
@PreAuthorize("hasRole('HOST')")
@RequiredArgsConstructor
public class HostBrandSettingsController {
    private final HostBrandSettingsService hostBrandSettingsService;

    @GetMapping
    @Operation(summary = "Lấy thông tin hiển thị/thương hiệu hiện hành của Host (UC88)")
    public ApiResponse<HostBrandResponse> getBrand(@AuthenticationPrincipal SessionIdentity identity) {
        return new ApiResponse<>(200, "Đã tải thông tin hiển thị của Host", hostBrandSettingsService.getBrand(identity));
    }

    @PostMapping(value = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Tải lên tệp logo mới cho thương hiệu Host (UC88)")
    public ApiResponse<HostLogoUploadResponse> uploadLogo(
            @AuthenticationPrincipal SessionIdentity identity,
            @RequestParam("file") MultipartFile file) {
        return new ApiResponse<>(200, "Tải lên logo thành công", hostBrandSettingsService.uploadLogo(identity, file));
    }

    @PutMapping
    @Operation(summary = "Cập nhật thông tin hiển thị/thương hiệu của Host (UC88)")
    public ApiResponse<HostBrandResponse> updateBrand(
            @AuthenticationPrincipal SessionIdentity identity,
            @Valid @RequestBody UpdateHostBrandRequest request) {
        return new ApiResponse<>(200, "Cập nhật thông tin hiển thị thành công",
                hostBrandSettingsService.updateBrand(identity, request));
    }
}
