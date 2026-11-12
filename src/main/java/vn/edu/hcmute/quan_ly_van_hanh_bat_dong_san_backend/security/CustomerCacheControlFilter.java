package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes;
import java.io.IOException;
public class CustomerCacheControlFilter extends OncePerRequestFilter {
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (CustomerRoutes.matches(path)) response.setHeader("Cache-Control", "no-store");
        chain.doFilter(request, response);
    }
}
