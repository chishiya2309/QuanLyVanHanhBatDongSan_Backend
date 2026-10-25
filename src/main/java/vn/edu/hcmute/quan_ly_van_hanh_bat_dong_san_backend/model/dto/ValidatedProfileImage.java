package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;
public record ValidatedProfileImage(byte[] content, String contentType, String extension) {
    @Override public String toString() { return "ValidatedProfileImage[redacted]"; }
}
