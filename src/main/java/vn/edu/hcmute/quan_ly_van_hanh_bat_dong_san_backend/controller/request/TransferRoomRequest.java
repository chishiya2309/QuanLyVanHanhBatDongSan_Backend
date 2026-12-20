package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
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
public class TransferRoomRequest {

    @Schema(description = "ID của phòng mới cần chuyển đến", example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890")
    @NotNull(message = RentalContractMessages.TRANSFER_ROOM_REQUIRED)
    private UUID newRoomId;

    @Schema(description = "Ngày thực hiện chuyển phòng", example = "2026-11-20")
    @NotNull(message = RentalContractMessages.TRANSFER_DATE_REQUIRED)
    private LocalDate transferDate;

    @Schema(description = "Giá thuê hàng tháng thỏa thuận cho phòng mới (VNĐ)", example = "4500000")
    @NotNull(message = RentalContractMessages.RENT_INVALID)
    @DecimalMin(value = "0.01", message = RentalContractMessages.RENT_INVALID)
    @DecimalMax(value = "999999999999", message = RentalContractMessages.RENT_MAX_EXCEEDED)
    private BigDecimal newRent;

    @Schema(description = "Ghi chú bàn giao, lý do chuyển phòng", example = "Khách chuyển sang phòng tầng 3 rộng hơn")
    private String handoverNote;

    @Schema(description = "Chỉ số điện chốt cuối của phòng cũ", example = "1250.5")
    @DecimalMin(value = "0.0", message = "Chỉ số điện không được âm")
    private BigDecimal oldRoomElectricityIndex;

    @Schema(description = "Chỉ số nước chốt cuối của phòng cũ", example = "45.0")
    @DecimalMin(value = "0.0", message = "Chỉ số nước không được âm")
    private BigDecimal oldRoomWaterIndex;

    @Schema(description = "Chỉ số điện bàn giao đầu của phòng mới", example = "310.0")
    @DecimalMin(value = "0.0", message = "Chỉ số điện không được âm")
    private BigDecimal newRoomElectricityIndex;

    @Schema(description = "Chỉ số nước bàn giao đầu của phòng mới", example = "12.0")
    @DecimalMin(value = "0.0", message = "Chỉ số nước không được âm")
    private BigDecimal newRoomWaterIndex;
}
