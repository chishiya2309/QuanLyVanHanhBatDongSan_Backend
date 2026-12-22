package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Yêu cầu thanh lý và quyết toán hợp đồng thuê (UC31)")
public class TerminateRentalContractRequest {

    @NotNull(message = "Vui lòng chọn ngày kết thúc thực tế")
    @Schema(description = "Ngày kết thúc thực tế của hợp đồng (YYYY-MM-DD)", example = "2026-11-15", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDate endedAt;

    @DecimalMin(value = "0.0", message = "Công nợ tồn đọng không được âm")
    @DecimalMax(value = "999999999999", message = "Công nợ tồn đọng không được vượt quá 999.999.999.999 VNĐ")
    @Schema(description = "Tổng công nợ tiền phòng và dịch vụ chưa thanh toán (để trống sẽ tự trích xuất từ hóa đơn chưa thanh toán)", example = "500000")
    private BigDecimal debtRemaining;

    @DecimalMin(value = "0.0", message = "Chi phí khấu trừ không được âm")
    @DecimalMax(value = "999999999999", message = "Chi phí khấu trừ không được vượt quá 999.999.999.999 VNĐ")
    @Schema(description = "Chi phí khấu trừ bồi thường hư hại tài sản hoặc dọn dẹp", example = "200000")
    @Builder.Default
    private BigDecimal deductionAmount = BigDecimal.ZERO;

    @NotBlank(message = "Vui lòng nhập lý do thanh lý hợp đồng")
    @Schema(description = "Lý do thanh lý / chấm dứt hợp đồng", example = "Hết hạn hợp đồng, khách chuyển công tác", requiredMode = Schema.RequiredMode.REQUIRED)
    private String reason;

    @Schema(description = "Giải trình chi tiết các khoản khấu trừ bồi thường (bắt buộc nếu deductionAmount > 0)", example = "Làm hỏng bản lề cửa phòng, bồi thường 200.000đ")
    private String deductionReason;

    @Valid
    @Schema(description = "Thông tin hạch toán hoàn trả tiền cọc ngay khi thanh lý (UC59, tùy chọn)")
    private CashLedgerRequests.DepositPayment refundPayment;
}
