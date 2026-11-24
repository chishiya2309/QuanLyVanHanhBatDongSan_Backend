package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.FundingController;

public class FundingCacheControlFilter extends OncePerRequestFilter {
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        String path=request.getRequestURI().substring(request.getContextPath().length());
        if(path.equals("/api/v1/banks") || path.equals(FundingController.BASE) || path.startsWith(FundingController.BASE+"/")
                || path.matches("/api/v1/rooms/[^/]+/payment-policy(?:/.*)?")) response.setHeader("Cache-Control","no-store");
        chain.doFilter(request,response);
    }
}
