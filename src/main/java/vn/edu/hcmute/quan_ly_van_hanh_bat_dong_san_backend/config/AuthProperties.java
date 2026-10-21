package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.net.URI;

@ConfigurationProperties("app.auth")
public record AuthProperties(String issuer, String audience, String privateKeyLocation, String publicKeyLocation,
                             String frontendOrigin, String frontendCallbackUrl, boolean secureCookies,
                             boolean googleEnabled) {
    public AuthProperties {
        if (issuer == null || issuer.isBlank() || audience == null || audience.isBlank())
            throw new IllegalArgumentException("JWT issuer and audience are required");
        URI origin = URI.create(frontendOrigin);
        URI callback = URI.create(frontendCallbackUrl);
        if (!origin.isAbsolute() || origin.getHost() == null || origin.getUserInfo() != null
                || origin.getQuery() != null || origin.getFragment() != null
                || (origin.getPath() != null && !origin.getPath().isEmpty())
                || !origin.resolve("/").equals(callback.resolve("/"))
                || callback.getUserInfo() != null || callback.getQuery() != null || callback.getFragment() != null)
            throw new IllegalArgumentException("Frontend callback must belong to the configured origin");
        if (!"https".equals(origin.getScheme()) && !("http".equals(origin.getScheme())
                && ("localhost".equals(origin.getHost()) || "127.0.0.1".equals(origin.getHost()))))
            throw new IllegalArgumentException("Frontend must use HTTPS except on localhost");
    }
}
