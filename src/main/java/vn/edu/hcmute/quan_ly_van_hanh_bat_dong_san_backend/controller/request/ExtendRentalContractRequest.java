package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RentalContractMessages;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExtendRentalContractRequest {

    @Schema(description = "Ngày kết thúc mới của hợp đồng thuê (phải sau ngày kết thúc hiện tại)", example = "2027-11-20")
    @NotNull(message = "Vui lòng chọn ngày kết thúc mới")
    private LocalDate newEndDate;

    @Schema(description = "Lý do gia hạn hợp đồng", example = "Khách thuê đồng ý ký phụ lục gia hạn thêm 6 tháng")
    @NotBlank(message = RentalContractMessages.EXTEND_REASON_REQUIRED)
    private String reason;
}
