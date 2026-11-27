package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AutoDraftBillingService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AutoDraftBillingService.JobLogPage;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AutoDraftBillingService.JobRunResponse;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/admin/auto-draft-jobs")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AutoDraftJobController {

    private final AutoDraftBillingService autoDraftBillingService;

    @GetMapping("/logs")
    @Operation(summary = "Xem nhật ký chạy tiến trình tự động lập hóa đơn nháp")
    public ApiResponse<JobLogPage> getLogs(@RequestParam(defaultValue = "0") int page) {
        return new ApiResponse<>(200, "Thành công", autoDraftBillingService.getJobLogs(page));
    }

    @PostMapping("/trigger")
    @Operation(summary = "Kích hoạt chạy thử tiến trình tự động lập hóa đơn nháp")
    public ApiResponse<JobRunResponse> trigger(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate runDate
    ) {
        return new ApiResponse<>(200, "Đã thực thi tiến trình tự động lập hóa đơn nháp.",
                autoDraftBillingService.triggerManualRun(runDate));
    }
}
