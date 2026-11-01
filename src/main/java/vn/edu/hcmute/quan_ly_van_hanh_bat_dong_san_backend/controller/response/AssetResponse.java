package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Asset;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record AssetResponse(UUID assetId, String name,
                            @Schema(description = "Giá trị nguyên VND", example = "8500000") BigDecimal purchaseValue,
                            AssetState condition, String note, Instant createdAt, Instant updatedAt) {
    public static AssetResponse from(Asset asset) {
        return new AssetResponse(asset.getId(), asset.getName(), asset.getPurchaseValue().amount(),
                asset.getCondition(), asset.getNote(), asset.getCreatedAt(), asset.getUpdatedAt());
    }
}
