package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogSystemCode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Snapshot chỉ số công tơ trong biên bản bàn giao (UC32)")
public class HandoverMeterItemResponse {

    @Schema(description = "ID snapshot")
    private UUID id;

    @Schema(description = "ID dịch vụ")
    private UUID serviceId;

    @Schema(description = "Tên dịch vụ (Điện, Nước...)")
    private String serviceName;

    @Schema(description = "Đơn vị tính")
    private String unit;

    @Schema(description = "Mã hệ thống (ELECTRICITY, WATER...)")
    private CatalogSystemCode systemCode;

    @Schema(description = "Chỉ số công tơ ghi nhận")
    private BigDecimal indexValue;

    @Schema(description = "Thời điểm ghi nhận snapshot")
    private Instant recordedAt;
}
