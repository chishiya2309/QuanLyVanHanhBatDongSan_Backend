package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RentalContractMessages;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateRentalContractRequest {

    @NotNull(message = RentalContractMessages.CUSTOMER_ROOM_REQUIRED)
    @Schema(description = "ID khách thuê đại diện", example = "bd2b0108-d9e3-4eca-9437-1340eecac251")
    private UUID customerId;

    @NotNull(message = RentalContractMessages.CUSTOMER_ROOM_REQUIRED)
    @Schema(description = "ID phòng cần thuê (phải ở trạng thái VACANT)", example = "696a0b01-bb4e-4d46-97e3-9cf36f5cdfa9")
    private UUID roomId;

    @NotNull(message = RentalContractMessages.START_DATE_REQUIRED)
    @Schema(description = "Ngày bắt đầu thuê", example = "2026-12-01")
    private LocalDate startDate;

    @NotNull(message = RentalContractMessages.END_DATE_REQUIRED)
    @Schema(description = "Ngày kết thúc thuê (phải sau ngày bắt đầu)", example = "2027-12-01")
    private LocalDate endDate;

    @NotNull(message = RentalContractMessages.RENT_REQUIRED)
    @DecimalMin(value = "0.01", message = RentalContractMessages.RENT_REQUIRED)
    @DecimalMax(value = "999999999999", message = RentalContractMessages.RENT_MAX_EXCEEDED)
    @Schema(description = "Giá thuê hàng tháng (VNĐ, > 0)", example = "4500000")
    private BigDecimal rent;

    @NotNull(message = RentalContractMessages.DEPOSIT_REQUIRED_MANDATORY)
    @DecimalMin(value = "0.0", message = RentalContractMessages.DEPOSIT_REQUIRED_NON_NEGATIVE)
    @DecimalMax(value = "999999999999", message = RentalContractMessages.DEPOSIT_MAX_EXCEEDED)
    @Schema(description = "Tiền cọc cam kết (VNĐ, >= 0)", example = "4500000")
    private BigDecimal depositRequired;

    @NotNull(message = RentalContractMessages.CYCLE_MONTHS_INVALID)
    @Min(value = 1, message = RentalContractMessages.CYCLE_MONTHS_INVALID)
    @Max(value = 60, message = RentalContractMessages.CYCLE_MONTHS_INVALID)
    @Builder.Default
    @Schema(description = "Chu kỳ thanh toán (số tháng, 1-60)", example = "1")
    private Integer cycleMonths = 1;

    @Min(value = 1, message = RentalContractMessages.BILLING_ANCHOR_INVALID)
    @Max(value = 31, message = RentalContractMessages.BILLING_ANCHOR_INVALID)
    @Schema(description = "Mốc ngày chốt tính hóa đơn hàng tháng (1-31, mặc định lấy ngày bắt đầu)", example = "1")
    private Integer billingAnchor;

    @Schema(description = "Ghi chú hợp đồng", example = "Khách thuê chính thức")
    private String note;

    @Valid
    @Schema(description = "Thông tin hạch toán thu tiền cọc ngay khi lập hợp đồng (UC59, tùy chọn)")
    private CashLedgerRequests.DepositPayment depositPayment;
}

