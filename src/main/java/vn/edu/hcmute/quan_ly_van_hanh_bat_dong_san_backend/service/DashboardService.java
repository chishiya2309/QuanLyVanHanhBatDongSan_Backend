package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.DashboardFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardChartsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardFilterOptionsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DashboardSummaryResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

import java.util.UUID;

public interface DashboardService {

    DashboardFilterOptionsResponse getFilterOptions(SessionIdentity identity, UUID areaId);

    DashboardSummaryResponse getSummary(SessionIdentity identity, DashboardFilterRequest filter, boolean refresh);

    DashboardChartsResponse getCharts(SessionIdentity identity, DashboardFilterRequest filter, boolean refresh);
}
