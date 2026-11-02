package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AssetPlacement;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.ALWAYS)
@Schema(description = "Lịch sử vị trí theo khoảng [fromAt, toAt); toAt null nghĩa là chưa kết thúc")
public record AssetPlacementResponse(UUID placementId, UUID assetId, UUID roomId, String roomCode, String roomName,
                                     Instant fromAt, Instant toAt, AssetState conditionAtStart) {
    public static AssetPlacementResponse from(AssetPlacement placement) {
        var room = placement.getRoom();
        return new AssetPlacementResponse(placement.getId(), placement.getAsset().getId(), room.getId(),
                room.getCode(), room.getName(), placement.getFromAt(), placement.getToAt(), placement.getConditionAtStart());
    }
}
