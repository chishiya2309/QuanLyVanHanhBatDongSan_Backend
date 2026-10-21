package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.AuthCookies;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SessionGrant;
import static org.junit.jupiter.api.Assertions.*;

class AuthConfigurationTest {
    @Test void insecureCookiesRequireLocalDevelopmentAndProdCannotOverrideTheGuard() {
        var production = new MockEnvironment(); production.setActiveProfiles("prod", "dev");
        var development = new MockEnvironment(); development.setActiveProfiles("dev");
        var config = new JwtConfig();
        assertThrows(IllegalStateException.class, () -> config.signingKey(properties(false, "http://localhost:3000"),
                new DefaultResourceLoader(), production));
        assertThrows(IllegalStateException.class, () -> config.signingKey(properties(false, "https://app.example.test"),
                new DefaultResourceLoader(), development));
        assertThrows(IllegalArgumentException.class, () -> new AuthProperties("crm", "web", "", "",
                "https://app.example.test", "https://evil.example/callback", true, false));
    }

    @Test void productionTokenCookiesAreSecureHttpOnlyAndDeletedWithTheSameScope() {
        var clock = new MutableClock();
        var cookies = new AuthCookies(properties(true, "https://app.example.test"), clock, new CookieCsrfTokenRepository());
        var response = new MockHttpServletResponse();
        cookies.issue(response, new SessionGrant("access", "refresh", clock.instant().plusSeconds(900), clock.instant().plusSeconds(604800), null));
        cookies.clear(response);
        for (String header : response.getHeaders("Set-Cookie")) {
            assertTrue(header.contains("Secure"));
            assertTrue(header.contains("HttpOnly"));
            assertTrue(header.contains("SameSite=Lax"));
            assertTrue(header.contains(header.startsWith("crm_access=") ? "Path=/api;" : "Path=/api/v1/auth;"));
        }
        assertEquals(2, response.getHeaders("Set-Cookie").stream().filter(h -> h.contains("Max-Age=0")).count());
    }

    private AuthProperties properties(boolean secure, String origin) {
        return new AuthProperties("crm", "web", "classpath:keys/test-private.pem", "classpath:keys/test-public.pem",
                origin, origin + "/auth/callback", secure, false);
    }
}
