package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.BillingScheduleStatus;

import java.util.List;
import java.util.UUID;

public record BillingScheduleFilterRequest(
        UUID propertyId,
        List<BillingScheduleStatus> statuses,
        Integer month,
        Integer year
) {
}
