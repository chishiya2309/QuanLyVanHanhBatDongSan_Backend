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
        if (CatalogRoutes.matches(request.getRequestURI().substring(request.getContextPath().length())))
            response.setHeader("Cache-Control", "no-store");
        chain.doFilter(request, response);
    }
}
