package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Hiện trạng tài sản trong biên bản bàn giao (UC32)")
public class HandoverAssetItemResponse {

    @Schema(description = "ID chi tiết tài sản bàn giao")
    private UUID id;

    @Schema(description = "ID tài sản")
    private UUID assetId;

    @Schema(description = "Tên tài sản")
    private String assetName;

    @Schema(description = "Tình trạng bàn giao")
    private AssetState condition;

    @Schema(description = "Ghi chú chi tiết")
    private String note;
}
