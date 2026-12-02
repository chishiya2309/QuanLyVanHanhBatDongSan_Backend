package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("app.ocr")
public record ReceiptOcrProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String apiKey,
        @DefaultValue("gemini-2.5-flash") String model,
        @DefaultValue("https://generativelanguage.googleapis.com") String baseUrl,
        @DefaultValue("6s") Duration timeout
) {
    public ReceiptOcrProperties {
        apiKey = apiKey == null ? "" : apiKey.strip();
        model = model == null || model.isBlank() ? "gemini-2.5-flash" : model.strip();
        baseUrl = baseUrl == null || baseUrl.isBlank()
                ? "https://generativelanguage.googleapis.com"
                : baseUrl.strip().replaceAll("/+$", "");
        if (timeout == null || timeout.isNegative() || timeout.isZero()) {
            timeout = Duration.ofSeconds(6);
        }
    }

    public boolean isVisionConfigured() {
        return enabled && !apiKey.isBlank();
    }
}
