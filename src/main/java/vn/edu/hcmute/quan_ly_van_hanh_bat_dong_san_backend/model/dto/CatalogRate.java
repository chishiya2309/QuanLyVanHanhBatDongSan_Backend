package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import java.time.Instant;
import java.util.UUID;

/** Immutable historical rate; callers supply the original contract cycle start as basisAt. */
public record CatalogRate(UUID serviceId, UUID priceRevisionId, Instant basisAt, Money unitPrice,
                          boolean prorate, boolean enabled) {}
