package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import java.util.UUID;

public record DashboardFilterRequest(
        String preset,
        String fromDate,
        String toDate,
        UUID areaId,
        UUID buildingId
) {
    public enum Preset {
        THIS_MONTH,
        LAST_MONTH,
        LAST_7_DAYS,
        LAST_30_DAYS,
        THIS_QUARTER,
        THIS_YEAR
    }
}
