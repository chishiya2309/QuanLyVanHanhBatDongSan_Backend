package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record CatalogServiceResponse(UUID id, CatalogSystemCode systemCode, String name, String unit,
        ChargeMethod method, boolean active, PricingStatus pricingStatus, BigDecimal defaultPrice,
        UUID currentPriceRevisionId, Instant effectiveFrom, long version) {
    public static CatalogServiceResponse from(CatalogService service, PriceRevision price) {
        return new CatalogServiceResponse(service.getId(), service.getSystemCode(), service.getName(), service.getUnit(),
                service.getMethod(), service.isActive(), service.getPricingStatus(), price == null ? null : price.getUnitPrice().amount(),
                price == null ? null : price.getId(), price == null ? null : price.getEffectiveFrom(), service.getVersion());
    }
}
