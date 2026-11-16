package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Chỉ số công tơ dịch vụ bàn giao (UC32)")
public class MeterSnapshotInput {

    @NotNull(message = "Mã dịch vụ không được để trống")
    @Schema(description = "ID của dịch vụ đo đếm (Điện, Nước)", requiredMode = Schema.RequiredMode.REQUIRED)
    private UUID serviceId;

    @NotNull(message = "Chỉ số công tơ không được để trống")
    @DecimalMin(value = "0.0", message = "Chỉ số công tơ dịch vụ không được âm")
    @Schema(description = "Chỉ số hiện tại của công tơ", example = "125.5", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal indexValue;
}
