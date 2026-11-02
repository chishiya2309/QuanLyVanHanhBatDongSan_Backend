package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AssetConditionRecord;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record AssetConditionHistoryItemResponse(UUID recordId, UUID assetId, AssetState condition, Instant recordedAt,
        UUID recordedByAccountId, String note, UUID placementId, UUID roomId, String roomCode, String roomName) {
    public static AssetConditionHistoryItemResponse from(AssetConditionRecord record) {
        var placement = record.getPlacement();
        var room = placement == null ? null : placement.getRoom();
        return new AssetConditionHistoryItemResponse(record.getId(), record.getAsset().getId(), record.getCondition(),
                record.getRecordedAt(), record.getRecordedBy().getId(), record.getNote(),
                placement == null ? null : placement.getId(), room == null ? null : room.getId(),
                room == null ? null : room.getCode(), room == null ? null : room.getName());
    }
}
