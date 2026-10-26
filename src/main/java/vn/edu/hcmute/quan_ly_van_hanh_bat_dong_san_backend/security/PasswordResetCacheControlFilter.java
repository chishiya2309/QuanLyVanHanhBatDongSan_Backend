package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.Set;

public class PasswordResetCacheControlFilter extends OncePerRequestFilter {
    private static final Set<String> ROUTES = Set.of("/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password/validate", "/api/v1/auth/reset-password");

    @Override protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                              @NonNull FilterChain chain) throws ServletException, IOException {
        String route = request.getRequestURI().substring(request.getContextPath().length());
        if (ROUTES.contains(route)) response.setHeader("Cache-Control", "no-store");
        chain.doFilter(request, response);
    }
}
