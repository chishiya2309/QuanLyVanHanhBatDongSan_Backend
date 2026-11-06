package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.annotation.JsonDeserialize;
import java.math.BigDecimal;

public record UpdateCatalogServiceRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 255, example = "Điện")
        @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 50, example = "kWh")
        @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String unit,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", maximum = "9999999999999999999", example = "3500")
        @JsonDeserialize(using = AssetRequestDeserializers.Amount.class) BigDecimal defaultPrice,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "0", description = "Version Host đã xem; xung đột yêu cầu tải lại")
        @JsonDeserialize(using = CatalogRequestFields.Version.class) Long version) {
    @JsonAnySetter public void rejectUnknown(String field, JsonNode value) { CatalogRequestFields.reject(field); }
}
