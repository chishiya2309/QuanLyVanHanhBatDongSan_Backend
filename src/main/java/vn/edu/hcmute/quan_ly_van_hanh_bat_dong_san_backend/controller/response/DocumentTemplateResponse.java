package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DocumentTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateVersion;

import java.time.Instant;
import java.util.UUID;

public record DocumentTemplateResponse(
        UUID id,
        String name,
        TemplateType type,
        String typeDisplay,
        String description,
        boolean isDefault,
        boolean active,
        int currentVersionNo,
        String currentFileName,
        Long currentFileSize,
        String currentFileType,
        String currentFileUrl,
        int versionCount,
        Instant createdAt,
        Instant updatedAt
) {
    public static DocumentTemplateResponse from(DocumentTemplate template) {
        TemplateVersion latest = template.getLatestVersion().orElse(null);
        return new DocumentTemplateResponse(
                template.getId(),
                template.getName(),
                template.getType(),
                template.getType() != null ? template.getType().getDisplayName() : null,
                template.getDescription(),
                template.isDefault(),
                template.isActive(),
                latest != null ? latest.getVersionNo() : 0,
                latest != null ? latest.getFileName() : null,
                latest != null ? latest.getFileSize() : 0L,
                latest != null ? latest.getFileType() : null,
                latest != null ? latest.getFileUrl() : null,
                template.getVersions() != null ? template.getVersions().size() : 0,
                template.getCreatedAt(),
                template.getUpdatedAt()
        );
    }
}

