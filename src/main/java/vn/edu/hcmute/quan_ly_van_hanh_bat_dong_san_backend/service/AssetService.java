package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.AssetSearchQuery;
import java.util.UUID;

public interface AssetService {
    PageResponse<AssetResponse> listAssets(AssetSearchQuery query);
    AssetResponse getAsset(UUID assetId);
    AssetResponse createAsset(CreateAssetRequest request);
    AssetResponse updateAsset(UUID assetId, UpdateAssetRequest request);
    AssetConditionRecordResponse recordCondition(UUID assetId, RecordAssetConditionRequest request);
    AssetPlacementResponse assignAsset(UUID assetId, AssignAssetPlacementRequest request);
    AssetPlacementResponse transferAsset(UUID assetId, TransferAssetRequest request);
    AssetHistoryResponse history(UUID assetId);
}
