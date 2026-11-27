package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.core.io.ByteArrayResource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialLedgerFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerDetailResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerPage;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

import java.util.UUID;

public interface CashLedgerQueryService {
    CashLedgerPage searchEntries(SessionIdentity identity, CashLedgerFilter filter, int page, int size,
                                 FinancialLedgerFilter financial);

    CashLedgerDetailResponse getEntryDetail(SessionIdentity identity, UUID entryId);

    AttachmentResource downloadAttachment(SessionIdentity identity, UUID entryId, UUID attachmentId, boolean inline);

    record AttachmentResource(ByteArrayResource resource, String fileName, String contentType, long fileSize, boolean inline) {}
}
