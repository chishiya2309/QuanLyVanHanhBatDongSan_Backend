package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateVersion;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TemplateVersionResponse(
        UUID id,
        int versionNo,
        String fileUrl,
        String fileName,
        Long fileSize,
        String fileType,
        String changeNote,
        List<String> detectedVariables,
        Instant createdAt
) {
    public static TemplateVersionResponse from(TemplateVersion tv) {
        return new TemplateVersionResponse(
                tv.getId(),
                tv.getVersionNo(),
                tv.getFileUrl(),
                tv.getFileName(),
                tv.getFileSize(),
                tv.getFileType(),
                tv.getChangeNote(),
                tv.getDetectedVariables(),
                tv.getCreatedAt()
        );
    }
}

