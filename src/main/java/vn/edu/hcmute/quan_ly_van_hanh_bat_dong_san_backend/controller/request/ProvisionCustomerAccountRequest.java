package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.annotation.JsonDeserialize;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record ProvisionCustomerAccountRequest(
    @JsonAlias("loginName")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 255, example = "0901234567", description = "Số điện thoại Việt Nam (10 số) hoặc email đăng nhập")
    @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String email,

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Password123@")
    @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String password,

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Password123@")
    @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String confirmPassword,

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", description = "Version hồ sơ Customer khi tải form")
    @JsonDeserialize(using = CustomerRequestFields.Version.class) Long customerVersion
) {
    @JsonAnySetter public void rejectUnknown(String field, JsonNode value) { CustomerRequestFields.reject(field); }
}
