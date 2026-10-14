package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import jakarta.validation.constraints.NotNull;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;

import java.util.UUID;

/** Authentication-derived identity and scope; never trust values from a request body. */
public record Principal(
        @NotNull UUID accountId,
        @NotNull AccountRole role,
        UUID hostId,
        UUID customerId
) {
}
