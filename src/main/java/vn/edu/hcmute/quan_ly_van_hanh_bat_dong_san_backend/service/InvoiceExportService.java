package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentPreviewResponse;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public interface InvoiceExportService {

    record ExportRequest(UUID templateVersionId, String format) {}

    record BatchExportRequest(List<UUID> invoiceIds, UUID templateVersionId) {}

    record ExportResult(
        UUID documentId,
        UUID invoiceId,
        String invoiceNumber,
        UUID templateVersionId,
        int templateVersionNo,
        String templateName,
        String format,
        String fileName,
        long fileSize,
        String downloadUrl,
        boolean reusedFromCache,
        Instant generatedAt
    ) {}

    record BatchFailureItem(UUID invoiceId, String invoiceNumber, String reason) {}

    record BatchExportResult(
        String batchKey,
        String fileName,
        long fileSize,
        String downloadUrl,
        int totalRequested,
        int successCount,
        int failedCount,
        List<BatchFailureItem> failures,
        Instant generatedAt
    ) {}

    record DownloadPayload(String fileName, String contentType, byte[] bytes) {
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof DownloadPayload that)) return false;
            return Objects.equals(fileName, that.fileName)
                    && Objects.equals(contentType, that.contentType)
                    && Arrays.equals(bytes, that.bytes);
        }

        @Override
        public int hashCode() {
            int result = Objects.hash(fileName, contentType);
            result = 31 * result + Arrays.hashCode(bytes);
            return result;
        }

        @Override
        public String toString() {
            return "DownloadPayload["
                    + "fileName=" + fileName
                    + ", contentType=" + contentType
                    + ", bytes=" + Arrays.toString(bytes)
                    + ']';
        }
    }

    ExportResult exportSingle(AccountRole role, UUID invoiceId, ExportRequest request);

    DocumentPreviewResponse preview(UUID invoiceId, UUID templateVersionId);

    byte[] streamPreview(String previewToken);

    BatchExportResult exportBatchZip(BatchExportRequest request);

    DownloadPayload downloadExportedDocument(AccountRole role, UUID documentId);

    DownloadPayload downloadBatchZip(String batchKey);
}
