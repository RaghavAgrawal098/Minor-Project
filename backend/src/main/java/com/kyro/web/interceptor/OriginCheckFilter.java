package com.kyro.web.interceptor;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.Set;

@Component
public class OriginCheckFilter extends OncePerRequestFilter {

    @Value("${kyro.public-base-url:}")
    private String publicBaseUrl;

    private static final Set<String> STATE_CHANGING_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        if (publicBaseUrl != null && !publicBaseUrl.isBlank() && STATE_CHANGING_METHODS.contains(request.getMethod())) {
            String source = request.getHeader("Origin");
            if (source == null || source.isBlank()) {
                source = request.getHeader("Referer");
            }

            if (source != null && !source.isBlank()) {
                try {
                    URI sourceUri = new URI(source);
                    String sourceHost = sourceUri.getHost();

                    URI publicUri = new URI(publicBaseUrl);
                    String publicHost = publicUri.getHost();

                    String requestHost = request.getServerName();

                    if (sourceHost != null && !sourceHost.equalsIgnoreCase(publicHost) && !sourceHost.equalsIgnoreCase(requestHost)) {
                        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                        request.getRequestDispatcher("/error/400").forward(request, response);
                        return;
                    }
                } catch (Exception e) {
                    response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                    request.getRequestDispatcher("/error/400").forward(request, response);
                    return;
                }
            }
        }

        filterChain.doFilter(request, response);
    }
}
