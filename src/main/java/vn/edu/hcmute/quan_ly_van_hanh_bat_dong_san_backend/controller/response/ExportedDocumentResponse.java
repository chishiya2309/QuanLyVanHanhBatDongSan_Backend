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
public class ExportedDocumentResponse {

    private UUID id;

    private UUID templateVersionId;

    private String templateName;

    private Integer versionNo;

    private String fileName;

    private String fileUrl;

    private String downloadUrl;

    private String format; // PDF, DOCX

    private Long fileSize;

    private Instant generatedAt;

    private String dataSnapshot;
}
