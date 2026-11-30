package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DepositContractMessages;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateDepositContractRequest {

    @NotNull(message = DepositContractMessages.CUSTOMER_ROOM_REQUIRED)
    private UUID customerId;

    @NotNull(message = DepositContractMessages.CUSTOMER_ROOM_REQUIRED)
    private UUID roomId;

    @NotNull(message = DepositContractMessages.RESERVED_FROM_REQUIRED)
    private LocalDate reservedFrom;

    @NotNull(message = DepositContractMessages.DEPOSIT_AMOUNT_INVALID)
    @DecimalMin(value = "0.01", message = DepositContractMessages.DEPOSIT_AMOUNT_INVALID)
    private BigDecimal amountRequired;

    @NotNull(message = DepositContractMessages.MOVE_IN_DATE_REQUIRED)
    private LocalDate moveInDate;

    private String note;

    @Valid
    private CashLedgerRequests.DepositPayment depositPayment;
}

