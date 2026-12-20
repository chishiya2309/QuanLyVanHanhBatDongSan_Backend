package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RentalContractMessages;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConvertDepositToRentalRequest {

    @NotNull(message = RentalContractMessages.START_DATE_REQUIRED)
    private LocalDate startDate;

    @NotNull(message = RentalContractMessages.END_DATE_REQUIRED)
    private LocalDate endDate;

    @NotNull(message = RentalContractMessages.RENT_REQUIRED)
    @DecimalMin(value = "0.01", message = RentalContractMessages.RENT_REQUIRED)
    @DecimalMax(value = "999999999999", message = RentalContractMessages.RENT_MAX_EXCEEDED)
    private BigDecimal rent;

    @DecimalMin(value = "0.0", message = RentalContractMessages.DEPOSIT_REQUIRED_NON_NEGATIVE)
    @DecimalMax(value = "999999999999", message = RentalContractMessages.DEPOSIT_MAX_EXCEEDED)
    private BigDecimal depositRequired;

    @Min(value = 1, message = RentalContractMessages.CYCLE_MONTHS_INVALID)
    @Max(value = 60, message = RentalContractMessages.CYCLE_MONTHS_INVALID)
    @Builder.Default
    private Integer cycleMonths = 1;

    @Min(value = 1, message = RentalContractMessages.BILLING_ANCHOR_INVALID)
    @Max(value = 31, message = RentalContractMessages.BILLING_ANCHOR_INVALID)
    @Builder.Default
    private Integer billingAnchor = 1;
}

