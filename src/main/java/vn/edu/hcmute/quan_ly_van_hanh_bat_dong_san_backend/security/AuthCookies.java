package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;

import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SessionGrant;
import java.time.*;
import java.util.Arrays;

@Component
@RequiredArgsConstructor
public class AuthCookies {
    public static final String ACCESS = "crm_access";
    public static final String REFRESH = "crm_refresh";
    private final AuthProperties properties;
    private final Clock clock;
    private final CsrfTokenRepository csrf;

    public void issue(HttpServletResponse response, SessionGrant grant) {
        write(response, ACCESS, grant.accessToken(), "/api", Duration.between(clock.instant(), grant.accessExpiresAt()));
        write(response, REFRESH, grant.refreshToken(), "/api/v1/auth", Duration.between(clock.instant(), grant.sessionExpiresAt()));
    }

    public void clear(HttpServletResponse response) {
        write(response, ACCESS, "", "/api", Duration.ZERO);
        write(response, REFRESH, "", "/api/v1/auth", Duration.ZERO);
    }

    public void resetCsrf(HttpServletRequest request, HttpServletResponse response) { csrf.saveToken(null, request, response); }

    public String read(HttpServletRequest request, String name) {
        if (request.getCookies() == null) return null;
        var found = Arrays.stream(request.getCookies()).filter(c -> name.equals(c.getName())).toList();
        return found.size() == 1 ? found.getFirst().getValue() : null;
    }

    private void write(HttpServletResponse response, String name, String value, String path, Duration lifetime) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(name, value).path(path)
                .httpOnly(true).secure(properties.secureCookies()).sameSite("Lax")
                .maxAge(lifetime.isNegative() ? Duration.ZERO : lifetime).build().toString());
    }
}
