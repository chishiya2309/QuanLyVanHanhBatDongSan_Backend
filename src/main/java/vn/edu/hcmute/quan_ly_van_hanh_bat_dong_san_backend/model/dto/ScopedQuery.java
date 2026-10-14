package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Scope comes from the authenticated account; page is zero-based. */
public record ScopedQuery(
        @NotNull UUID hostId,
        UUID customerId,
        String filter,
        @NotNull @Min(0) Integer page,
        @NotNull @Min(1) Integer pageSize
) {
}
