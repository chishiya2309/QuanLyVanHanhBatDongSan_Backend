package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import java.util.Arrays;
import java.util.Objects;

public record ValidatedProfileImage(byte[] content, String contentType, String extension) {
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ValidatedProfileImage that)) return false;
        return Arrays.equals(content, that.content)
                && Objects.equals(contentType, that.contentType)
                && Objects.equals(extension, that.extension);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(contentType, extension);
        result = 31 * result + Arrays.hashCode(content);
        return result;
    }

    @Override public String toString() { return "ValidatedProfileImage[redacted]"; }
}
