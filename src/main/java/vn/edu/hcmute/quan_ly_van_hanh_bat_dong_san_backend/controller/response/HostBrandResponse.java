package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.time.Instant;
import java.util.UUID;

public record HostBrandResponse(
        UUID hostId,
        String businessName,
        String officeAddress,
        String businessPhone,
        String businessEmail,
        String logoUrl,
        String logoObjectKey,
        Instant updatedAt
) {
}
