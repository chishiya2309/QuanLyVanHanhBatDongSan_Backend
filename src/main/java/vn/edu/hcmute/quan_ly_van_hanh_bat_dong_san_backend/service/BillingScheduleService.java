package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.BillingScheduleFilterRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.BillingScheduleOverviewResponse;

public interface BillingScheduleService {

    BillingScheduleOverviewResponse getBillingSchedules(BillingScheduleFilterRequest filter);
}
