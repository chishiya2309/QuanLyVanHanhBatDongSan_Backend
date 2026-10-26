package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;

import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.*;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthenticationService;
import java.io.IOException;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.LOCKED;

@Component
@RequiredArgsConstructor
@Slf4j
public class GoogleLoginHandlers implements AuthenticationSuccessHandler, AuthenticationFailureHandler {
    public static final String PENDING_ID = GoogleLoginHandlers.class.getName() + ".pending";
    private final AuthenticationService authentication;
    private final AuthCookies cookies;
    private final AuthProperties properties;

    @Override public void onAuthenticationSuccess(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                                  @NonNull Authentication authenticated) throws IOException {
        String outcome;
        try {
            if (!(authenticated.getPrincipal() instanceof OidcUser user) || user.getSubject() == null)
                throw new IllegalStateException("Expected a verified OIDC identity");
            var result = authentication.google(user.getSubject());
            if (result.pendingId() != null) {
                request.getSession().setAttribute(PENDING_ID, result.pendingId());
                outcome = "link_required";
            } else {
                cookies.issue(response, result.grant());
                invalidate(request);
                outcome = "success";
            }
        } catch (RuntimeException e) {
            invalidate(request);
            outcome = e instanceof AuthFailure failure && LOCKED.equals(failure.getMessage()) ? "account_locked" : "error";
            log.warn("Google login did not complete: exceptionType={}", e.getClass().getSimpleName());
        } finally { SecurityContextHolder.clearContext(); }
        redirect(response, outcome);
    }

    @Override public void onAuthenticationFailure(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                                  @NonNull AuthenticationException exception) throws IOException {
        boolean cancelled = exception instanceof OAuth2AuthenticationException oauth
                && "access_denied".equals(oauth.getError().getErrorCode());
        invalidate(request);
        SecurityContextHolder.clearContext();
        redirect(response, cancelled ? "cancelled" : "error");
    }

    private void redirect(HttpServletResponse response, String outcome) throws IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
        response.sendRedirect(properties.frontendCallbackUrl() + "?status=" + outcome);
    }

    private void invalidate(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) session.invalidate();
    }
}
