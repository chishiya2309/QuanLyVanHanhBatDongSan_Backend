package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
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
    ) {
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof VoucherFilePayload that)) return false;
            return fileSize == that.fileSize
                    && Arrays.equals(bytes, that.bytes)
                    && Objects.equals(fileName, that.fileName)
                    && Objects.equals(contentType, that.contentType);
        }

        @Override
        public int hashCode() {
            int result = Objects.hash(fileName, contentType, fileSize);
            result = 31 * result + Arrays.hashCode(bytes);
            return result;
        }

        @Override
        public String toString() {
            return "VoucherFilePayload["
                    + "bytes=" + Arrays.toString(bytes)
                    + ", fileName=" + fileName
                    + ", contentType=" + contentType
                    + ", fileSize=" + fileSize
                    + ']';
        }
    }
}
