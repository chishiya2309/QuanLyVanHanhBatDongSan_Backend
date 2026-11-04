package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.jspecify.annotations.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

public class GoogleAuthCacheControlFilter extends OncePerRequestFilter {
    @Override protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                              @NonNull FilterChain chain) throws ServletException, IOException {
        String route = request.getRequestURI().substring(request.getContextPath().length());
        if (route.startsWith("/api/v1/auth/google")) {
            response.setHeader("Cache-Control", "no-store");
            response.setHeader("Referrer-Policy", "no-referrer");
        }
        chain.doFilter(request, response);
    }
}
