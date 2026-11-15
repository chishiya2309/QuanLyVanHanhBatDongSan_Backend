package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.service.ProvisionalChargeService;
import java.util.*;

@RestController @RequiredArgsConstructor
@RequestMapping("/api/v1/provisional-charges/customer/periods")
@PreAuthorize("hasRole('CUSTOMER')")
@SecurityRequirement(name="accessCookie")
@Tag(name="UC39 – Tạm tính dịch vụ Customer")
public class CustomerProvisionalChargeController {
    private final ProvisionalChargeService service;
    @GetMapping
    @Operation(summary="Danh sách kỳ chưa chốt của Customer",description="Chỉ đọc; OPEN và chưa ISSUED. Kết quả rỗng có code nghiệp vụ.")
    public ResponseEntity<ApiResponse<List<ProvisionalPeriodHeaderDto>>> periods() {
        return ProvisionalHttp.list(service.getCustomerUnclosedPeriods());
    }
    @GetMapping("/{periodId}")
    @Operation(summary="Chi tiết tạm tính dịch vụ một kỳ",description="Không gồm tiền thuê/cọc/công nợ. ETag trùng trả 304 sau kiểm tra quyền; token cũ trả dữ liệu mới.")
    public ResponseEntity<ApiResponse<ProvisionalChargeDetailResponse>> detail(@PathVariable UUID periodId,
            @Parameter(description="ETag từ lần xem trước, gồm dấu ngoặc kép")
            @RequestHeader(name=HttpHeaders.IF_NONE_MATCH,required=false) String token) {
        return ProvisionalHttp.detail(service.getCustomerProvisionalDetail(periodId),token);
    }
}
