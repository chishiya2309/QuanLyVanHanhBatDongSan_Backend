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
@Schema(description = "Dịch vụ đo đếm có thể ghi nhận chỉ số công tơ ban đầu (UC32)")
public class AvailableServiceItemResponse {

    @Schema(description = "ID dịch vụ")
    private UUID serviceId;

    @Schema(description = "Tên dịch vụ (Điện, Nước...)")
    private String serviceName;

    @Schema(description = "Đơn vị tính (kWh, m3...)")
    private String unit;

    @Schema(description = "Mã hệ thống (ELECTRICITY, WATER...)")
    private CatalogSystemCode systemCode;

    @Schema(description = "Chỉ số ban đầu mặc định hoặc đã lưu")
    private BigDecimal initialIndex;
}
