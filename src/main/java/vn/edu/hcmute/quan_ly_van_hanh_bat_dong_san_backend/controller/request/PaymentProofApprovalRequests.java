package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.OverpaymentHandling;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class PaymentProofApprovalRequests {

    private PaymentProofApprovalRequests() {}

    public record ApproveProofRequest(
            BigDecimal actualReceivedAmount,
            OverpaymentHandling overpaymentHandling,
            @Size(max = 500, message = "Ghi chú xử lý tiền thừa không được vượt quá 500 ký tự.")
            String overpaymentNote,
            UUID fundingSourceId
    ) {
        public static ApproveProofRequest empty() {
            return new ApproveProofRequest(null, null, null, null);
        }
    }

    public record BatchApproveProofRequest(
            @NotEmpty(message = "Danh sách biên lai cần duyệt không được để trống.")
            @Size(max = 50, message = "Chỉ được duyệt nhanh tối đa 50 biên lai mỗi lần.")
            List<@NotNull(message = "Mã biên lai không hợp lệ.") UUID> proofIds
    ) {}

    public record RejectProofRequest(
            @NotBlank(message = "Vui lòng chọn hoặc nhập lý do từ chối biên lai.")
            @Size(max = 500, message = "Lý do từ chối không được vượt quá 500 ký tự.")
            String reason
    ) {}
}
