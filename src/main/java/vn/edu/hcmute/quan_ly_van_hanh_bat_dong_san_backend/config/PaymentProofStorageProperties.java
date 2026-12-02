package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("app.payment-proofs.s3")
public record PaymentProofStorageProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String bucket,
        @DefaultValue("") String region,
        @DefaultValue("15m") Duration urlTtl,
        @DefaultValue("10485760") long maxBytes
) {
    public PaymentProofStorageProperties {
        bucket = bucket == null ? "" : bucket.strip();
        region = region == null ? "" : region.strip();
        if (maxBytes <= 0 || urlTtl == null || urlTtl.isNegative() || urlTtl.isZero()
                || urlTtl.compareTo(Duration.ofDays(7)) > 0) {
            throw new IllegalArgumentException("Invalid payment proof storage properties");
        }
        if (enabled && (bucket.isBlank() || region.isBlank())) {
            throw new IllegalArgumentException("Payment proof S3 bucket and region are required when enabled");
        }
    }
}
