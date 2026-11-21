package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateVariable;

public record TemplateVariableResponse(
        String key,
        String description,
        TemplateType type,
        boolean required,
        String sampleValue
) {
    public static TemplateVariableResponse from(TemplateVariable v) {
        return new TemplateVariableResponse(
                v.getKey(),
                v.getDescription(),
                v.getType(),
                v.isRequired(),
                v.getSampleValue()
        );
    }
}

