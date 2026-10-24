package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;

import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SessionService;

@Component
@RequiredArgsConstructor
@Slf4j
public class SessionActivityInterceptor implements HandlerInterceptor {
    private final SessionService sessions;

    @Override public void afterCompletion(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                          @NonNull Object handler, Exception exception) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (exception != null || response.getStatus() < 200 || response.getStatus() >= 300
                || !(handler instanceof HandlerMethod method) || !method.hasMethodAnnotation(UserActivity.class)
                || authentication == null || !(authentication.getPrincipal() instanceof SessionIdentity identity)) return;
        try { sessions.recordActivity(identity.sessionId()); }
        catch (RuntimeException e) { log.warn("Session activity update failed: exceptionType={}", e.getClass().getSimpleName()); }
    }
}
