package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class CashVoucherDtos {

    private CashVoucherDtos() {}

    public record TemplateOptionItem(
            UUID templateId,
            UUID templateVersionId,
            String templateName,
            Integer versionNo,
            boolean isDefault
    ) {}

    public record CashVoucherExportOptionsResponse(
            UUID entryId,
            String direction,
            TemplateType templateType,
            UUID defaultTemplateVersionId,
            List<TemplateOptionItem> templates,
            List<String> supportedFormats
    ) {}

    public record CashVoucherExportResponse(
            UUID exportedDocumentId,
            UUID entryId,
            TemplateType templateType,
            UUID templateVersionId,
            String fileName,
            String format,
            long fileSize,
            String downloadUrl,
            boolean reusedFromCache,
            Instant generatedAt
    ) {}

    public record VoucherFilePayload(
            byte[] bytes,
            String fileName,
            String contentType,
            long fileSize
    ) {}
}
