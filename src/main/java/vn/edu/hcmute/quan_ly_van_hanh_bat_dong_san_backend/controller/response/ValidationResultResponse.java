package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.ValidationResult;

import java.util.List;

public record ValidationResultResponse(
        boolean valid,
        List<String> detectedVariables,
        List<String> missingRequiredVariables,
        List<String> unsupportedVariables
) {
    public static ValidationResultResponse from(ValidationResult vr) {
        return new ValidationResultResponse(
                vr.isValid(),
                vr.getDetectedVariables(),
                vr.getMissingRequiredVariables(),
                vr.getUnsupportedVariables()
        );
    }
}

