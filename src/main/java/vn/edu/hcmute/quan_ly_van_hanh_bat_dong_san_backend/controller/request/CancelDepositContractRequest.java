package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DepositContractMessages;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CancelDepositContractRequest {

    @NotBlank(message = DepositContractMessages.CANCEL_REASON_REQUIRED)
    @Size(max = 500, message = "Lý do hủy đặt cọc không được vượt quá 500 ký tự")
    private String reason;

    @Valid
    private CashLedgerRequests.DepositPayment refundPayment;
}

