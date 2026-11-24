package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DocumentData;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentExportOptionsResponse {

    private String sourceSummary;

    private String sourceStatus;

    private boolean eligibleForExport;

    private String ineligibleReason;

    private UUID defaultTemplateVersionId;

    @Builder.Default
    private List<TemplateOption> availableTemplates = new ArrayList<>();

    private DocumentData extractedData;

    @Builder.Default
    private List<String> templateVariables = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TemplateOption {
        private UUID templateId;
        private String name;
        private TemplateType type;
        private boolean isDefault;
        private UUID latestVersionId;
        private Integer versionNo;
        private String fileType;
        @Builder.Default
        private List<String> detectedVariables = new ArrayList<>();
    }
}
