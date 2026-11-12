package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

public final class ModelValues {
    private ModelValues() {
    }

    public static String requiredText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value.trim();
    }

    public static String optionalText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
