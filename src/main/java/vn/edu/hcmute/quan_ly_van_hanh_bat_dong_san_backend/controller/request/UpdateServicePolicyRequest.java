package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonDeserialize;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import java.math.BigDecimal;
import java.util.*;

@JsonDeserialize(using = ServicePolicyRequestDeserializer.class)
public record UpdateServicePolicyRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") Long version,
        ChargeMethod method,
        @Schema(minimum = "0", maximum = "9999999999999999999") BigDecimal defaultPrice,
        Boolean prorate,
        @ArraySchema(minItems = 1, schema = @Schema(implementation = BuildingSelection.class)) List<BuildingSelection> buildings,
        @JsonIgnore @Schema(hidden = true) Set<String> supplied) {
    public boolean has(String field) { return supplied != null && supplied.contains(field); }
    public record BuildingSelection(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID buildingId,
            @Schema(description = "Bắt buộc khi tạo cấu hình; thiếu nghĩa giữ nguyên nếu cấu hình đã tồn tại") Boolean defaultForNewRoom) {}
}
