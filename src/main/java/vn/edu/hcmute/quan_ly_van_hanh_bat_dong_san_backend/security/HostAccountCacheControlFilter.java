package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountRoutes;
import java.io.IOException;

public class HostAccountCacheControlFilter extends OncePerRequestFilter {
    @Override protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                              @NonNull FilterChain chain) throws ServletException, IOException {
        String route = request.getRequestURI().substring(request.getContextPath().length());
        if (HostAccountRoutes.matches(route)) response.setHeader("Cache-Control", "no-store");
        chain.doFilter(request, response);
    }
}
