package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonDeserialize;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;

public record RecordAssetConditionRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "DAMAGED")
        @JsonDeserialize(using = AssetRequestDeserializers.Condition.class) AssetState condition,
        @Schema(maxLength = 2000, description = "Ghi chú lần kiểm tra, độc lập với ghi chú chung")
        @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String note
) {}
