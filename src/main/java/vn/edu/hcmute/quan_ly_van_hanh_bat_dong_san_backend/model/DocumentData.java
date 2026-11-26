package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.*;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Value Object capturing all extracted values and repeating tables
 * to be interpolated into a document template.
 * Persisted as JSONB in exported_documents.data_snapshot.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DocumentData implements Serializable {

    private TemplateType type;

    @Builder.Default
    private Map<String, String> values = new LinkedHashMap<>();

    @Builder.Default
    private Map<String, List<Map<String, String>>> tables = new LinkedHashMap<>();

    @JsonIgnore
    @Builder.Default
    private transient Map<String, byte[]> images = new LinkedHashMap<>();
}
