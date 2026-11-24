package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateHandoverReportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HandoverReportResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HandoverTemplateResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverType;

import java.util.List;
import java.util.UUID;

public interface HandoverService {

    HandoverTemplateResponse getHandoverTemplate(UUID contractId, HandoverType type);

    HandoverReportResponse createHandoverReport(UUID contractId, CreateHandoverReportRequest request);

    HandoverReportResponse updateDraftHandoverReport(UUID contractId, UUID reportId, CreateHandoverReportRequest request);

    HandoverReportResponse confirmHandoverReport(UUID contractId, UUID reportId);

    List<HandoverReportResponse> getHandoverReports(UUID contractId);

    HandoverReportResponse getHandoverReportDetail(UUID contractId, UUID reportId);
}
