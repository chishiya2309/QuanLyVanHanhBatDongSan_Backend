package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;

import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.http.*;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.*;
import java.io.IOException;
import java.time.Clock;
import java.util.Date;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogMessages;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.*;

@Component
@RequiredArgsConstructor
@Slf4j
public class SecurityErrors implements AuthenticationEntryPoint, AccessDeniedHandler {
    private final ObjectMapper json;
    private final Clock clock;

    @Override public void commence(HttpServletRequest request, @NonNull HttpServletResponse response,
                                   @NonNull AuthenticationException exception) throws IOException {
        AuthFailure failure = exception instanceof AuthFailure f ? f : null;
        String route = request.getRequestURI().substring(request.getContextPath().length());
        if (route.startsWith("/api/v1/provisional-charges/")) {
            boolean forbidden = failure != null && failure.getStatus() == HttpStatus.FORBIDDEN;
            write(request, response, forbidden ? HttpStatus.FORBIDDEN : HttpStatus.UNAUTHORIZED,
                    forbidden ? "Không có quyền truy cập chức năng này."
                            : "Phiên đăng nhập đã hết hạn hoặc không hợp lệ. Vui lòng đăng nhập lại.");
            return;
        }
        if (CatalogRoutes.matches(route)) {
            boolean missingScope = failure != null && PROFILE_MISSING.equals(failure.getMessage());
            write(request, response, missingScope ? HttpStatus.FORBIDDEN : HttpStatus.UNAUTHORIZED,
                    missingScope ? CatalogMessages.FORBIDDEN : CatalogMessages.SESSION_INVALID);
            return;
        }
        if (CustomerRoutes.matches(route)) {
            boolean forbidden = failure != null && (PROFILE_MISSING.equals(failure.getMessage())
                    || (CustomerRoutes.RENTAL_PROFILE.equals(route) && failure.getStatus() == HttpStatus.FORBIDDEN));
            write(request, response, forbidden ? HttpStatus.FORBIDDEN : HttpStatus.UNAUTHORIZED,
                    forbidden ? CustomerMessages.FORBIDDEN : CustomerMessages.SESSION_INVALID);
            return;
        }
        if (AssetRoutes.matches(route)) {
            boolean missingScope = failure != null && PROFILE_MISSING.equals(failure.getMessage());
            write(request, response, missingScope ? HttpStatus.FORBIDDEN : HttpStatus.UNAUTHORIZED,
                    missingScope ? AssetMessages.FORBIDDEN : AssetMessages.SESSION_INVALID);
            return;
        }
        if (HostAccountRoutes.matches(route)) {
            write(request, response, HttpStatus.UNAUTHORIZED, HostAccountMessages.SESSION_INVALID);
            return;
        }
        if (route.equals("/api/v1/profile")) {
            write(request, response, HttpStatus.UNAUTHORIZED,
                    vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProfileMessages.SESSION_INVALID);
            return;
        }
        if (route.equals("/api/v1/auth/change-password")) {
            if (failure != null && failure.getStatus() == HttpStatus.FORBIDDEN) {
                write(request, response, HttpStatus.FORBIDDEN,
                        vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChangePasswordMessages.ACCOUNT_NOT_ALLOWED);
                return;
            }
            write(request, response, HttpStatus.UNAUTHORIZED,
                    vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChangePasswordMessages.SESSION_INVALID);
            return;
        }
        boolean legacy = !route.startsWith("/api/");
        write(request, response, failure == null ? legacy ? HttpStatus.FORBIDDEN : HttpStatus.UNAUTHORIZED : failure.getStatus(),
                failure == null ? legacy ? ACCESS_DENIED : SESSION_INVALID : failure.getMessage());
    }

    @Override public void handle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                 org.springframework.security.access.@NonNull AccessDeniedException exception) throws IOException {
        log.warn("Security rejected {} {}: status=403 reason={}", request.getMethod(), request.getRequestURI(),
                exception.getClass().getSimpleName());
        String route = request.getRequestURI().substring(request.getContextPath().length());
        write(request, response, HttpStatus.FORBIDDEN, exception instanceof CsrfException ? CSRF_INVALID
                : CatalogRoutes.matches(route) ? CatalogMessages.FORBIDDEN
                : CustomerRoutes.matches(route) ? CustomerMessages.FORBIDDEN
                : AssetRoutes.matches(route) ? AssetMessages.FORBIDDEN
                : HostAccountRoutes.matches(route) ? HostAccountMessages.FORBIDDEN : ACCESS_DENIED);
    }

    private void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String message) throws IOException {
        ErrorResponse body = new ErrorResponse();
        body.setTimestamp(Date.from(clock.instant()));
        body.setStatus(status.value());
        body.setPath(request.getRequestURI());
        body.setError(status.getReasonPhrase());
        body.setMessage(message);
        if (request.getRequestURI().substring(request.getContextPath().length()).startsWith("/api/v1/provisional-charges/")) {
            body.setCode(status == HttpStatus.UNAUTHORIZED ? "INVALID_SESSION" : "ACCESS_DENIED");
            body.setIsStale(false);
        }
        response.setStatus(status.value());
        if (status == HttpStatus.UNAUTHORIZED) response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        json.writeValue(response.getOutputStream(), body);
    }
}
