package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentPreviewResponse {

    private String previewToken;

    private String previewUrl;

    private Instant expiresAt;

    private UUID templateVersionId;

    private String templateName;

    private Integer versionNo;
}
