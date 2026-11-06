package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.annotation.JsonDeserialize;

public record ChangeCatalogServiceStatusRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        @JsonDeserialize(using = CatalogRequestFields.Flag.class) Boolean active,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "1")
        @JsonDeserialize(using = CatalogRequestFields.Version.class) Long version) {
    @JsonAnySetter public void rejectUnknown(String field, JsonNode value) { CatalogRequestFields.reject(field); }
}
