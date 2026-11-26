package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.BillingScheduleFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.BillingScheduleOverviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.BillingScheduleStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.BillingScheduleService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/billing-schedules")
@RequiredArgsConstructor
public class BillingScheduleController {

    private final BillingScheduleService billingScheduleService;

    @GetMapping
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<ApiResponse<BillingScheduleOverviewResponse>> getBillingSchedules(
            @RequestParam(required = false) UUID propertyId,
            @RequestParam(required = false) List<BillingScheduleStatus> status,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year
    ) {
        BillingScheduleFilterRequest filter = new BillingScheduleFilterRequest(propertyId, status, month, year);
        BillingScheduleOverviewResponse response = billingScheduleService.getBillingSchedules(filter);
        return ResponseEntity.ok(new ApiResponse<>(200, "Lấy lịch lập hóa đơn thành công", response));
    }
}
