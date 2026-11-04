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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.GoogleAuthenticationService;
import java.io.IOException;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VerifiedGoogleIdentity;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

@Component
@RequiredArgsConstructor
@Slf4j
public class GoogleLoginHandlers implements AuthenticationSuccessHandler, AuthenticationFailureHandler {
    public static final String PENDING_ID = GoogleLoginHandlers.class.getName() + ".pending";
    private final GoogleAuthenticationService authentication;
    private final MeterRegistry metrics;
    private final AuthCookies cookies;
    private final AuthProperties properties;

    @Override public void onAuthenticationSuccess(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                                  @NonNull Authentication authenticated) throws IOException {
        String outcome = "error";
        var timer = Timer.start(metrics);
        try {
            if (!(authenticated.getPrincipal() instanceof OidcUser user) || user.getSubject() == null)
                throw new IllegalStateException("Expected a verified OIDC identity");
            var token = user.getIdToken();
            var result = authentication.google(new VerifiedGoogleIdentity(user.getSubject(), token.getEmail(),
                    Boolean.TRUE.equals(token.getEmailVerified()), token.getClaimAsString("hd"), user.getFullName()));
            if (result.pendingId() != null) {
                request.getSession().setAttribute(PENDING_ID, result.pendingId());
                request.getSession().setMaxInactiveInterval(900);
                outcome = "onboarding_required";
            } else {
                cookies.issue(response, result.grant());
                invalidate(request);
                outcome = "success";
            }
        } catch (RuntimeException e) {
            invalidate(request);
            if (e instanceof AuthFailure failure) {
                if (LOCKED.equals(failure.getMessage())) outcome = "account_locked";
                else if (GOOGLE_EMAIL_UNSUPPORTED.equals(failure.getMessage())) outcome = "email_not_supported";
                else if (failure.getStatus() == org.springframework.http.HttpStatus.CONFLICT) outcome = "conflict";
            } else if (identityConflict(e)) outcome = "conflict";
            log.warn("Google login did not complete: exceptionType={}", e.getClass().getSimpleName());
        } finally {
            cookies.resetCsrf(request, response);
            SecurityContextHolder.clearContext();
            metrics.counter("auth.google.callbacks", "outcome", outcome).increment();
            timer.stop(metrics.timer("auth.google.callback", "outcome", outcome));
        }
        redirect(response, outcome);
    }

    @Override public void onAuthenticationFailure(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                                  @NonNull AuthenticationException exception) throws IOException {
        boolean cancelled = exception instanceof OAuth2AuthenticationException oauth
                && "access_denied".equals(oauth.getError().getErrorCode());
        invalidate(request);
        SecurityContextHolder.clearContext();
        metrics.counter("auth.google.callbacks", "outcome", cancelled ? "cancelled" : "error").increment();
        redirect(response, cancelled ? "cancelled" : "error");
    }

    private boolean identityConflict(RuntimeException exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation) {
                String constraint = violation.getConstraintName();
                if ("uk_external_provider_subject".equals(constraint) || "uk_external_account_provider".equals(constraint)) return true;
            }
        }
        return false;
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
