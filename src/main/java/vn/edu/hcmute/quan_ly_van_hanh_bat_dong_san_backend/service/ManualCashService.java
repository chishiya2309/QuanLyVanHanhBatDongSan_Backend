package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.web.multipart.MultipartFile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerRequests.Manual;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ManualCashDtos.ManualCashConfirmationResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ManualCashDtos.ManualCashInitResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ManualCashDtos.StagedAttachmentResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashLedgerQueryService.AttachmentResource;

import java.util.List;
import java.util.UUID;

public interface ManualCashService {
    ManualCashInitResponse initManualForm(UUID hostId);

    List<StagedAttachmentResponse> stageAttachments(UUID hostId, List<MultipartFile> files);

    AttachmentResource previewStagedAttachment(UUID hostId, UUID tempId);

    void discardStagedAttachments(UUID hostId, List<UUID> tempIds);

    ManualCashConfirmationResponse createManualEntry(UUID hostId, UUID accountId, String idempotencyKey, Manual request);
}
