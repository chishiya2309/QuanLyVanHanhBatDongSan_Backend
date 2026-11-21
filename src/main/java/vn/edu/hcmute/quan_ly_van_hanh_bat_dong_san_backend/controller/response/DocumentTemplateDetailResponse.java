package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DocumentTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateVersion;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public record DocumentTemplateDetailResponse(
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
        List<String> currentDetectedVariables,
        List<TemplateVersionResponse> versions,
        boolean usedInExport,
        Instant createdAt,
        Instant updatedAt
) {
    public static DocumentTemplateDetailResponse from(DocumentTemplate template, boolean usedInExport) {
        TemplateVersion latest = template.getLatestVersion().orElse(null);
        List<TemplateVersionResponse> versionResponses = (template.getVersions() != null)
                ? template.getVersions().stream().map(TemplateVersionResponse::from).toList()
                : Collections.emptyList();

        return new DocumentTemplateDetailResponse(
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
                latest != null ? latest.getDetectedVariables() : Collections.emptyList(),
                versionResponses,
                usedInExport,
                template.getCreatedAt(),
                template.getUpdatedAt()
        );
    }
}

