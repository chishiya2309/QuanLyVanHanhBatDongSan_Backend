package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import java.time.Duration;
import java.util.Set;

@ConfigurationProperties("app.profile.s3")
public record ProfileStorageProperties(@DefaultValue("false") boolean enabled, @DefaultValue("") String bucket,
        @DefaultValue("") String region, @DefaultValue("10m") Duration urlTtl,
        @DefaultValue("5242880") long maxBytes, @DefaultValue("25000000") long maxPixels,
        @DefaultValue({"JPEG", "PNG"}) Set<String> allowedFormats) {
    public ProfileStorageProperties {
        bucket = bucket == null ? "" : bucket.strip();
        region = region == null ? "" : region.strip();
        if (maxBytes <= 0 || maxPixels <= 0 || urlTtl == null || urlTtl.isNegative() || urlTtl.isZero()
                || urlTtl.compareTo(Duration.ofDays(7)) > 0 || allowedFormats == null || allowedFormats.isEmpty()
                || !Set.of("JPEG", "PNG").containsAll(allowedFormats))
            throw new IllegalArgumentException("Invalid profile image limits");
        if (enabled && (bucket.isBlank() || region.isBlank()))
            throw new IllegalArgumentException("Profile S3 bucket and region are required when enabled");
    }
}
