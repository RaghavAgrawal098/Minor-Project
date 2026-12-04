package com.kyro.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kyro.common.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.Set;

/**
 * Defence in depth next to CSRF: when PUBLIC_BASE_URL is set, state-changing requests whose Origin
 * (or Referer) host is neither the public host nor the request host are rejected.
 */
@Component
public class OriginCheckFilter extends OncePerRequestFilter {

    private static final Set<String> STATE_CHANGING = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final String publicBaseUrl;
    private final ObjectMapper objectMapper;

    public OriginCheckFilter(@Value("${kyro.public-base-url:}") String publicBaseUrl, ObjectMapper objectMapper) {
        this.publicBaseUrl = publicBaseUrl;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (publicBaseUrl != null && !publicBaseUrl.isBlank() && STATE_CHANGING.contains(request.getMethod())) {
            String source = request.getHeader("Origin");
            if (source == null || source.isBlank()) source = request.getHeader("Referer");
            if (source != null && !source.isBlank() && !"null".equals(source)) {
                try {
                    String sourceHost = new URI(source).getHost();
                    String publicHost = new URI(publicBaseUrl).getHost();
                    if (sourceHost == null || (!sourceHost.equalsIgnoreCase(publicHost)
                            && !sourceHost.equalsIgnoreCase(request.getServerName()))) {
                        reject(response);
                        return;
                    }
                } catch (Exception e) {
                    reject(response);
                    return;
                }
            }
        }
        chain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), ApiError.of(HttpStatus.FORBIDDEN, "Cross-origin request rejected."));
    }
}
