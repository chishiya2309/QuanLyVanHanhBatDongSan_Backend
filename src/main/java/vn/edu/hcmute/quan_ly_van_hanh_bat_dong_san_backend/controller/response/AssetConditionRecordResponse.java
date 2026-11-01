package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AssetConditionRecord;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record AssetConditionRecordResponse(UUID recordId, UUID assetId, AssetState condition,
                                           Instant recordedAt, UUID recordedByAccountId, String note) {
    public static AssetConditionRecordResponse from(AssetConditionRecord record) {
        return new AssetConditionRecordResponse(record.getId(), record.getAsset().getId(), record.getCondition(),
                record.getRecordedAt(), record.getRecordedBy().getId(), record.getNote());
    }
}
