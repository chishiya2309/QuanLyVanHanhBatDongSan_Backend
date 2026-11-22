package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

public record ExpiryThresholdResponse(int expiryThresholdDays, Source source) {
    public enum Source {
        HOST_OVERRIDE, BACKEND_DEFAULT
    }
}
