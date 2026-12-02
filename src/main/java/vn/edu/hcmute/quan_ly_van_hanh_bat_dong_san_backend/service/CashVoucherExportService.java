package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashVoucherExportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashVoucherDtos.CashVoucherExportOptionsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashVoucherDtos.CashVoucherExportResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashVoucherDtos.VoucherFilePayload;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

import java.util.UUID;

public interface CashVoucherExportService {

    CashVoucherExportOptionsResponse getExportOptions(SessionIdentity identity, UUID entryId);

    DocumentPreviewResponse preview(SessionIdentity identity, UUID entryId, CashVoucherExportRequest request);

    CashVoucherExportResponse export(SessionIdentity identity, UUID entryId, CashVoucherExportRequest request);

    VoucherFilePayload download(SessionIdentity identity, UUID documentId, boolean inline);
}
