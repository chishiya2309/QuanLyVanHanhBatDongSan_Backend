package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RentalContractMessages;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateActiveRentalContractRequest {

    @DecimalMin(value = "0.0", message = RentalContractMessages.DEPOSIT_REQUIRED_NON_NEGATIVE)
    @DecimalMax(value = "999999999999", message = RentalContractMessages.DEPOSIT_MAX_EXCEEDED)
    @Schema(description = "Tiền cọc cam kết thỏa thuận lại (VNĐ, >= 0)", example = "5000000")
    private BigDecimal depositRequired;

    @Min(value = 1, message = RentalContractMessages.CYCLE_MONTHS_INVALID)
    @Max(value = 60, message = RentalContractMessages.CYCLE_MONTHS_INVALID)
    @Schema(description = "Chu kỳ thanh toán (số tháng, 1-60)", example = "3")
    private Integer cycleMonths;

    @Min(value = 1, message = RentalContractMessages.BILLING_ANCHOR_INVALID)
    @Max(value = 31, message = RentalContractMessages.BILLING_ANCHOR_INVALID)
    @Schema(description = "Mốc ngày chốt tính hóa đơn hàng tháng (1-31)", example = "5")
    private Integer billingAnchor;

    @Schema(description = "Ghi chú bổ sung", example = "Bổ sung đăng ký tạm trú và thẻ từ thang máy số 02")
    private String note;

    @Size(max = 500, message = "Thông tin liên hệ bổ sung không được vượt quá 500 ký tự")
    @Schema(description = "Thông tin liên hệ bổ sung (VD: SĐT khẩn cấp người thân)", example = "SĐT khẩn cấp người thân: 0909111222")
    private String contactInfo;
}

