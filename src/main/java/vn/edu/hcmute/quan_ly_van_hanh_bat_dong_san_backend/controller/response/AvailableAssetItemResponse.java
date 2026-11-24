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
@Schema(description = "Thông tin tài sản sẵn có trong phòng để bàn giao (UC32)")
public class AvailableAssetItemResponse {

    @Schema(description = "ID tài sản")
    private UUID assetId;

    @Schema(description = "Tên tài sản")
    private String assetName;

    @Schema(description = "Tình trạng hiện tại của tài sản")
    private AssetState currentCondition;

    @Schema(description = "Ghi chú tài sản")
    private String note;

    @Schema(description = "Tình trạng tài sản tại thời điểm nhận phòng (từ biên bản MOVE_IN hoặc ban đầu)")
    private AssetState initialCondition;

    @Schema(description = "Ghi chú tài sản tại thời điểm nhận phòng")
    private String initialNote;
}
