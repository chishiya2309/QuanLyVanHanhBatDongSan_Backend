package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Thông tin hiện trạng tài sản bàn giao (UC32)")
public class AssetConditionInput {

    @NotNull(message = "Mã tài sản không được để trống")
    @Schema(description = "ID của tài sản trong phòng", requiredMode = Schema.RequiredMode.REQUIRED)
    private UUID assetId;

    @NotNull(message = "Tình trạng tài sản không được để trống")
    @Schema(description = "Tình trạng hiện tại của tài sản (GOOD, DAMAGED, REPAIRING, RETIRED)", example = "GOOD", requiredMode = Schema.RequiredMode.REQUIRED)
    private AssetState condition;

    @Schema(description = "Ghi chú chi tiết về tình trạng tài sản", example = "Máy lạnh hoạt động tốt, đã vệ sinh lưới lọc")
    private String note;
}
