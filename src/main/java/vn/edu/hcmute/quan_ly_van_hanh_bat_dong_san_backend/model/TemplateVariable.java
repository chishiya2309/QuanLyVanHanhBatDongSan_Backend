package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TemplateVariable {
    private String key; // e.g. "{ten_khach_thue}"
    private String description;
    private TemplateType type;
    private boolean required;
    private String sampleValue;
}

