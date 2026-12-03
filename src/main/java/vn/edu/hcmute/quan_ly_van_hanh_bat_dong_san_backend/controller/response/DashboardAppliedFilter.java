package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.time.LocalDate;
import java.util.UUID;

public record DashboardAppliedFilter(
        LocalDate fromDate,
        LocalDate toDate,
        String preset,
        UUID areaId,
        String areaName,
        Boolean areaActive,
        UUID buildingId,
        String buildingName,
        Boolean buildingActive,
        boolean defaultFilter
) {}
