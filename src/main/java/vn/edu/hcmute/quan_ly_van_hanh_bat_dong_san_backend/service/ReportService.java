package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ReportFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyDto;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

public interface ReportService {

    OccupancyDto occupancy(SessionIdentity identity, ReportFilter filter);
}
