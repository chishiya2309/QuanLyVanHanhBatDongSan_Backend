package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.util.List;
import java.util.UUID;

public record DashboardFilterOptionsResponse(
        List<AreaOption> areas,
        List<BuildingOption> buildings
) {
    public record AreaOption(
            UUID id,
            String name,
            boolean active,
            String statusLabel
    ) {}

    public record BuildingOption(
            UUID id,
            UUID areaId,
            String name,
            boolean active,
            String statusLabel
    ) {}
}
