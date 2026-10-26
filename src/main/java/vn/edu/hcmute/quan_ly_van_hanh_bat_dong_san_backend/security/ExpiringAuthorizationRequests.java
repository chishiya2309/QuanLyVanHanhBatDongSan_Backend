package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;

import jakarta.servlet.http.*;
import org.jspecify.annotations.NonNull;
import org.springframework.security.oauth2.client.web.*;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import java.time.*;

public class ExpiringAuthorizationRequests implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {
    private static final String CREATED = ExpiringAuthorizationRequests.class.getName() + ".created";
    private final HttpSessionOAuth2AuthorizationRequestRepository delegate = new HttpSessionOAuth2AuthorizationRequestRepository();
    private final Clock clock;

    public ExpiringAuthorizationRequests(Clock clock) { this.clock = clock; }

    @Override public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(CREATED) instanceof Instant created)
                || !clock.instant().isBefore(created.plus(Duration.ofMinutes(5)))) return null;
        return delegate.loadAuthorizationRequest(request);
    }

    @Override public void saveAuthorizationRequest(OAuth2AuthorizationRequest authorization, @NonNull HttpServletRequest request,
                                                   @NonNull HttpServletResponse response) {
        delegate.saveAuthorizationRequest(authorization, request, response);
        if (authorization != null) {
            request.getSession().setMaxInactiveInterval(300);
            request.getSession().setAttribute(CREATED, clock.instant());
            request.getSession().removeAttribute(GoogleLoginHandlers.PENDING_ID);
        }
    }

    @Override public OAuth2AuthorizationRequest removeAuthorizationRequest(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response) {
        OAuth2AuthorizationRequest authorization = loadAuthorizationRequest(request);
        delegate.removeAuthorizationRequest(request, response);
        if (request.getSession(false) != null) request.getSession(false).removeAttribute(CREATED);
        return authorization;
    }
}
