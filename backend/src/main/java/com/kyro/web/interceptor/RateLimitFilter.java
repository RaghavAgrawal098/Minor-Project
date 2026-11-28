package com.kyro.web.interceptor;

import com.kyro.service.RateLimiterService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiterService rateLimiterService;

    @Value("${kyro.trusted-proxy-hops:0}")
    private int trustedProxyHops;

    public String getClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank() && trustedProxyHops > 0) {
            String[] parts = xff.split(",");
            int idx = parts.length - trustedProxyHops;
            if (idx >= 0 && idx < parts.length) {
                return parts[idx].trim();
            } else if (parts.length > 0) {
                return parts[0].trim();
            }
        }
        return request.getRemoteAddr();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String path = request.getRequestURI();
        String method = request.getMethod();

        if ("POST".equalsIgnoreCase(method)) {
            String ip = getClientIp(request);
            if ("/auth/login".equals(path)) {
                String email = request.getParameter("email");
                if (!rateLimiterService.allowLoginIp(ip) || !rateLimiterService.allowLoginAccount(ip, email)) {
                    response.setStatus(429);
                    request.getRequestDispatcher("/error/429").forward(request, response);
                    return;
                }
            } else if ("/auth/register".equals(path)) {
                if (!rateLimiterService.allowRegisterIp(ip)) {
                    response.setStatus(429);
                    request.getRequestDispatcher("/error/429").forward(request, response);
                    return;
                }
            }
        }

        filterChain.doFilter(request, response);
    }
}
