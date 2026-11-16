package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogSystemCode;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Lượng tiêu thụ dịch vụ đo đếm giữa lúc nhận và trả phòng (UC33)")
public class MeterConsumptionResponse {

    @Schema(description = "ID dịch vụ đo đếm")
    private UUID serviceId;

    @Schema(description = "Tên dịch vụ đo đếm")
    private String serviceName;

    @Schema(description = "Đơn vị tính")
    private String unit;

    @Schema(description = "Mã hệ thống (ELECTRICITY, WATER...)")
    private CatalogSystemCode systemCode;

    @Schema(description = "Chỉ số ban đầu khi nhận phòng")
    private BigDecimal initialIndex;

    @Schema(description = "Chỉ số chốt khi trả phòng")
    private BigDecimal finalIndex;

    @Schema(description = "Lượng tiêu thụ (Chỉ số chốt - Chỉ số nhận)")
    private BigDecimal consumption;
}
