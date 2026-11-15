package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.usage;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@SecurityRequirement(name = "accessCookie")
@Tag(name = "Period Usage & Adjustments", description = "UC38. Ghi nhận số lượng, phí và giảm trừ theo kỳ; chỉ ghi nhận đầu vào, không tính tiền.")
public class UsageController {
    private final UsageService service;

    @GetMapping("/billing-periods/{periodId}/usage-context")
    @Operation(summary = "Xem bối cảnh ghi nhận dịch vụ theo kỳ", description = "Cung cấp thông tin phòng, kỳ, dịch vụ QUANTITY/CUSTOM và các khoản đã ghi.")
    public ApiResponse<UsageDtos.UsageContext> getUsageContext(@PathVariable UUID periodId) {
        var data = service.getContext(periodId);
        return new ApiResponse<>(200, "Lấy bối cảnh kỳ và dịch vụ thành công", data);
    }

    @PostMapping("/service-usages/quantity")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Ghi mới số lượng sử dụng dịch vụ QUANTITY", description = "Luồng chính. Chỉ ghi nhận khi chưa có bản ghi, kỳ OPEN và hóa đơn chưa ISSUED.")
    public ApiResponse<UsageDtos.SavedUsageResponse> recordQuantity(@RequestBody UsageRequests.RecordQuantity body) {
        var result = service.recordQuantity(body);
        return new ApiResponse<>(201, "Ghi nhận số lượng dịch vụ thành công", result);
    }

    @PostMapping("/service-usages/custom-fee")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Ghi mới phí thực tế dịch vụ CUSTOM", description = "Luồng 3a. Không yêu cầu quantity, không mặc định quantity = 1.")
    public ApiResponse<UsageDtos.SavedUsageResponse> recordCustomFee(@RequestBody UsageRequests.RecordCustomFee body) {
        var result = service.recordCustomFee(body);
        return new ApiResponse<>(201, "Ghi nhận phí dịch vụ thực tế thành công", result);
    }

    @PostMapping("/period-adjustments/fee")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Thêm phí phát sinh không gắn dịch vụ", description = "Luồng 3b. Tạo PeriodAdjustment loại FEE cho kỳ; không yêu cầu chọn dịch vụ.")
    public ApiResponse<UsageDtos.SavedAdjustmentResponse> addFeeAdjustment(@RequestBody UsageRequests.AddFeeAdjustment body) {
        var result = service.addFeeAdjustment(body);
        return new ApiResponse<>(201, "Thêm phí phát sinh thành công", result);
    }

    @PostMapping("/period-adjustments/discount")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Thêm khoản giảm trừ", description = "Luồng 3c. Tạo PeriodAdjustment loại DISCOUNT cho kỳ; số tiền là độ lớn không âm.")
    public ApiResponse<UsageDtos.SavedAdjustmentResponse> addDiscountAdjustment(@RequestBody UsageRequests.AddDiscountAdjustment body) {
        var result = service.addDiscountAdjustment(body);
        return new ApiResponse<>(201, "Thêm khoản giảm trừ thành công", result);
    }
}
