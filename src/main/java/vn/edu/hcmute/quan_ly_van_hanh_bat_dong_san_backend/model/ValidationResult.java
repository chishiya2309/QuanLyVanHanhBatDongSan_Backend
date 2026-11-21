package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ValidationResult {
    private boolean valid;
    @Builder.Default
    private List<String> detectedVariables = new ArrayList<>();
    @Builder.Default
    private List<String> missingRequiredVariables = new ArrayList<>();
    @Builder.Default
    private List<String> unsupportedVariables = new ArrayList<>();
}

