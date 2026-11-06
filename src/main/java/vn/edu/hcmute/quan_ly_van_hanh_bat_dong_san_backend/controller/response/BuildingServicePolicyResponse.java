package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record BuildingServicePolicyResponse(UUID configurationId, UUID buildingId, String buildingName, boolean defaultForNewRoom,
        BigDecimal unitPrice, Boolean prorate, boolean enabled, UUID currentPriceRevisionId, Instant effectiveFrom) {
    public static BuildingServicePolicyResponse from(BuildingServiceConfig config, PriceRevision price) {
        return new BuildingServicePolicyResponse(config.getId(), config.getBuilding().getId(), config.getBuilding().getName(),
                config.isDefaultForNewRoom(), price.getUnitPrice() == null ? null : price.getUnitPrice().amount(),
                price.getProrate(), price.isEnabled(), price.getId(), price.getEffectiveFrom());
    }
}
