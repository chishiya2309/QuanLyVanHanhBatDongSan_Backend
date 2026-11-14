package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.jspecify.annotations.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogRoutes;
import java.io.IOException;

public class CatalogCacheControlFilter extends OncePerRequestFilter {
    @Override protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
            @NonNull FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.equals("/api/v1/billing-periods") || path.equals("/api/v1/meter-readings") || path.startsWith("/api/v1/meter-readings/")
                || CatalogRoutes.matches(path) || vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RoomServiceMessages.matches(path))
            response.setHeader("Cache-Control", "no-store");
        chain.doFilter(request, response);
    }
}
