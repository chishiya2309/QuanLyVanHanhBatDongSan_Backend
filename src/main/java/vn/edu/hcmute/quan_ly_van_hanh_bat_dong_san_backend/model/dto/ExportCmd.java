package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Command DTO for exporting or previewing documents (UC78, UC79, UC34, UC35).
 * Encapsulates the source, template, desired format, and Host-provided override values (Trường hợp 2).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExportCmd {

    private UUID sourceId;

    private TemplateType sourceType;

    private UUID templateVersionId;

    @Builder.Default
    private String format = "PDF"; // PDF or DOCX

    @Builder.Default
    private Map<String, String> overrideValues = new LinkedHashMap<>();
}
