package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.net.URI;
import java.time.Duration;

@ConfigurationProperties("app.password-reset")
public record PasswordResetProperties(String frontendUrl, Brevo brevo) {
    public PasswordResetProperties {
        brevo = brevo == null ? new Brevo(null, null, null, null, null, null) : brevo;
    }

    public URI frontendUri(AuthProperties auth) {
        URI origin = URI.create(auth.frontendOrigin());
        URI url = frontendUrl == null || frontendUrl.isBlank() ? origin.resolve("/reset-password") : URI.create(frontendUrl);
        if (!url.isAbsolute() || !origin.resolve("/").equals(url.resolve("/"))
                || url.getUserInfo() != null || url.getQuery() != null || url.getFragment() != null)
            throw new IllegalArgumentException("Password reset URL must belong to the configured frontend origin");
        return url;
    }

    public record Brevo(String apiKey, String senderEmail, String senderName, URI baseUrl,
                        Duration connectTimeout, Duration readTimeout) {
        public Brevo {
            baseUrl = baseUrl == null ? URI.create("https://api.brevo.com") : baseUrl;
            senderName = senderName == null || senderName.isBlank() ? "RentOps" : senderName;
            connectTimeout = connectTimeout == null ? Duration.ofSeconds(3) : connectTimeout;
            readTimeout = readTimeout == null ? Duration.ofSeconds(5) : readTimeout;
            if (connectTimeout.isNegative() || connectTimeout.isZero() || readTimeout.isNegative() || readTimeout.isZero())
                throw new IllegalArgumentException("Brevo timeouts must be positive");
            if (baseUrl.getHost() == null || baseUrl.getUserInfo() != null || baseUrl.getQuery() != null
                    || baseUrl.getFragment() != null || (!"https".equals(baseUrl.getScheme())
                    && !("http".equals(baseUrl.getScheme()) && ("localhost".equals(baseUrl.getHost()) || "127.0.0.1".equals(baseUrl.getHost())))))
                throw new IllegalArgumentException("Brevo API requires HTTPS except on localhost");
        }

        @Override public String toString() { return "Brevo[redacted]"; }
    }
}
