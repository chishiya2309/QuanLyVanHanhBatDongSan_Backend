package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonDeserialize;
import java.math.BigDecimal;

public record CreateAssetRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 255, example = "Máy lạnh Panasonic")
        @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", maximum = "9999999999999999999",
                description = "Số nguyên VND, không làm tròn phần lẻ", example = "8500000")
        @JsonDeserialize(using = AssetRequestDeserializers.Amount.class) BigDecimal purchaseValue
) {}
