package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.annotation.JsonDeserialize;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.VehicleType;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record UpdateCustomerVehicleRequest(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    @JsonDeserialize(using = CustomerRequestFields.Type.class) VehicleType type,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 255, example = "59A1-123.45")
    @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String plateNumber,
    @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String note,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0")
    @JsonDeserialize(using = CustomerRequestFields.Version.class) Long version,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", description = "Version hồ sơ Customer khi tải form")
    @JsonDeserialize(using = CustomerRequestFields.Version.class) Long customerVersion
) {
    @JsonAnySetter public void rejectUnknown(String field, JsonNode value) { CustomerRequestFields.reject(field); }
}
