package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DashboardMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.DashboardFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardChartsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardFilterOptionsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardSummaryResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.DashboardService;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/filter-options")
    @Operation(summary = "Danh sách khu vực và tòa nhà cho bộ lọc Dashboard (UC09)")
    public ResponseEntity<ApiResponse<DashboardFilterOptionsResponse>> getFilterOptions(
            @Parameter(hidden = true) @AuthenticationPrincipal SessionIdentity identity,
            @RequestParam(required = false) UUID areaId) {
        var data = dashboardService.getFilterOptions(identity, areaId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, DashboardMessages.LOADED_FILTER_OPTIONS, data));
    }

    @GetMapping("/summary")
    @Operation(summary = "Tổng quan KPI vận hành, công nợ và tài chính Dashboard (UC09)")
    public ResponseEntity<ApiResponse<DashboardSummaryResponse>> getSummary(
            @Parameter(hidden = true) @AuthenticationPrincipal SessionIdentity identity,
            @ModelAttribute DashboardFilterRequest filter,
            @RequestParam(defaultValue = "false") boolean refresh) {
        var data = dashboardService.getSummary(identity, filter, refresh);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, DashboardMessages.LOADED_SUMMARY, data));
    }

    @GetMapping("/charts")
    @Operation(summary = "Biểu đồ thực thu, thực chi, lợi nhuận và tỷ lệ lấp đầy Dashboard (UC09)")
    public ResponseEntity<ApiResponse<DashboardChartsResponse>> getCharts(
            @Parameter(hidden = true) @AuthenticationPrincipal SessionIdentity identity,
            @ModelAttribute DashboardFilterRequest filter,
            @RequestParam(defaultValue = "false") boolean refresh) {
        var data = dashboardService.getCharts(identity, filter, refresh);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, DashboardMessages.LOADED_CHARTS, data));
    }
}
