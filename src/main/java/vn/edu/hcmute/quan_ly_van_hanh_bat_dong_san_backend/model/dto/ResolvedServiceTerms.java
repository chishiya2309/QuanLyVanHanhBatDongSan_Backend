package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import java.time.Instant;
import java.util.UUID;

/** Disabled rooms return no inherited price/prorate; revision evidence identifies the decision. */
public record ResolvedServiceTerms(UUID roomServiceConfigId, Instant basisAt, Money unitPrice, Boolean prorate,
        boolean enabled, UUID catalogPriceRevisionId, UUID buildingPriceRevisionId, UUID roomPriceRevisionId) {}
