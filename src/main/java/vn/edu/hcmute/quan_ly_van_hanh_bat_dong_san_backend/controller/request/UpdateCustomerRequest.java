package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.annotation.JsonDeserialize;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.IdentityType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerInfo;
import java.time.LocalDate;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record UpdateCustomerRequest(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 255, example = "Nguyễn Văn An")
    @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String fullName,
    @Schema(maxLength = 255, example = "0901234567")
    @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String phone,
    @Schema(maxLength = 255, example = "an@example.com")
    @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String email,
    @JsonDeserialize(using = CustomerRequestFields.Identity.class) IdentityType identityType,
    @Schema(maxLength = 255)
    @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String identityNo,
    @Schema(type = "string", format = "date", example = "2000-05-20")
    @JsonDeserialize(using = CustomerRequestFields.Date.class) LocalDate birthDate,
    @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String address,
    @JsonDeserialize(using = AssetRequestDeserializers.Text.class) String note,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0")
    @JsonDeserialize(using = CustomerRequestFields.Version.class) Long version
) {
    @JsonAnySetter public void rejectUnknown(String field, JsonNode value) { CustomerRequestFields.reject(field); }
    public CustomerInfo info() { return new CustomerInfo(fullName, phone, email, identityType, identityNo, birthDate, address, note); }
}
