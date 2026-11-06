package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.annotation.JsonDeserialize;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import java.math.BigDecimal;

public record CreateCatalogServiceRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 255, example = "Internet")
        @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 50, example = "tháng")
        @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String unit,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "FIXED")
        @JsonDeserialize(using = CatalogRequestFields.Method.class) ChargeMethod method,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", maximum = "9999999999999999999", example = "100000", description = "Số nguyên VND; 0 là giá miễn phí được nhập rõ ràng")
        @JsonDeserialize(using = AssetRequestDeserializers.Amount.class) BigDecimal defaultPrice) {
    @JsonAnySetter public void rejectUnknown(String field, JsonNode value) { CatalogRequestFields.reject(field); }
}
