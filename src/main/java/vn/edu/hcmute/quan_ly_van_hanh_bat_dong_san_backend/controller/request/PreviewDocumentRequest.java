package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PreviewDocumentRequest {

    private TemplateType sourceType;

    private UUID sourceId;

    private UUID templateVersionId;

    @Builder.Default
    private Map<String, String> overrideValues = new LinkedHashMap<>();
}
