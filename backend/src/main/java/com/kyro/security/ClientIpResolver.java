package com.kyro.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Resolves the client IP honouring exactly TRUSTED_PROXY_HOPS entries of X-Forwarded-For
 * (Vercel + Render = 2). With 0 hops the header is ignored (cannot be spoofed).
 */
@Component
public class ClientIpResolver {

    private final int trustedProxyHops;

    public ClientIpResolver(@Value("${kyro.trusted-proxy-hops:0}") int trustedProxyHops) {
        this.trustedProxyHops = trustedProxyHops;
    }

    public String resolve(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank() && trustedProxyHops > 0) {
            String[] parts = xff.split(",");
            int idx = parts.length - trustedProxyHops;
            if (idx >= 0 && idx < parts.length) return parts[idx].trim();
            return parts[0].trim();
        }
        return request.getRemoteAddr();
    }
}
