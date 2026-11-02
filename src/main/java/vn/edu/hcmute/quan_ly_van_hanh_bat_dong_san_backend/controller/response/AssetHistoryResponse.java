package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.util.List;
import java.util.UUID;

public record AssetHistoryResponse(UUID assetId, List<AssetPlacementResponse> locationHistory,
                                   List<AssetConditionHistoryItemResponse> conditionHistory) {
    public AssetHistoryResponse {
        locationHistory = List.copyOf(locationHistory);
        conditionHistory = List.copyOf(conditionHistory);
    }
}
