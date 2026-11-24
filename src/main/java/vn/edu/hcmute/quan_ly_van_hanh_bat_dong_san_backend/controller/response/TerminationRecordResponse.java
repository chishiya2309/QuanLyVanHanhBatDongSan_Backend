package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.SettlementStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TerminationRecord;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Thông tin biên bản thanh lý và quyết toán tài chính hợp đồng thuê (UC31)")
public class TerminationRecordResponse {

    @Schema(description = "ID biên bản thanh lý")
    private UUID id;

    @Schema(description = "ID hợp đồng thuê")
    private UUID rentalContractId;

    @Schema(description = "Mã số hợp đồng thuê")
    private String contractNumber;

    @Schema(description = "Tên khách thuê đại diện")
    private String customerName;

    @Schema(description = "Mã phòng thuê hiện tại")
    private String roomCode;

    @Schema(description = "Tên phòng thuê hiện tại")
    private String roomName;

    @Schema(description = "Ngày kết thúc thực tế")
    private LocalDate endedAt;

    @Schema(description = "Tiền đặt cọc cam kết ban đầu đang giữ")
    private BigDecimal depositHeld;

    @Schema(description = "Tổng công nợ tồn đọng (tiền phòng, dịch vụ)")
    private BigDecimal debtRemaining;

    @Schema(description = "Chi phí khấu trừ bồi thường hư hại")
    private BigDecimal deductionAmount;

    @Schema(description = "Số tiền quyết toán (>0: hoàn trả khách, <0: khách nộp bù, =0: cân bằng)")
    private BigDecimal refundDue;

    @Schema(description = "Lý do thanh lý hợp đồng")
    private String reason;

    @Schema(description = "Diễn giải chi tiết lý do khấu trừ")
    private String deductionReason;

    @Schema(description = "Trạng thái quyết toán tài chính: CONFIRMED, SETTLED, CANCELLED")
    private SettlementStatus status;

    @Schema(description = "Thời điểm ghi nhận thanh lý")
    private Instant recordedAt;

    @Schema(description = "Họ tên người thực hiện thanh lý")
    private String createdByName;

    public static TerminationRecordResponse from(TerminationRecord record) {
        if (record == null) {
            return null;
        }
        var contract = record.getRentalContract();
        var customer = contract != null ? contract.getCustomer() : null;
        var tenancy = contract != null ? contract.getCurrentTenancy() : null;
        var room = tenancy != null ? tenancy.getRoom() : null;
        var createdBy = record.getCreatedBy();

        return TerminationRecordResponse.builder()
                .id(record.getId())
                .rentalContractId(contract != null ? contract.getId() : null)
                .contractNumber(contract != null ? contract.getContractNumber() : null)
                .customerName(customer != null ? customer.getFullName() : null)
                .roomCode(room != null ? room.getCode() : null)
                .roomName(room != null ? room.getName() : null)
                .endedAt(record.getEndedAt())
                .depositHeld(record.getDepositHeld())
                .debtRemaining(record.getDebtRemaining())
                .deductionAmount(record.getDeductionAmount())
                .refundDue(record.getRefundDue())
                .reason(record.getReason())
                .deductionReason(record.getDeductionReason())
                .status(record.getStatus())
                .recordedAt(record.getRecordedAt())
                .createdByName(createdBy != null ? createdBy.getLoginName() : null)
                .build();
    }
}
