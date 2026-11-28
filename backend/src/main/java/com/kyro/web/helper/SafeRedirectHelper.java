package com.kyro.web.helper;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.net.URI;

@Component
public class SafeRedirectHelper {

    public String safeNextUrl(String candidate, HttpServletRequest request) {
        if (candidate == null || candidate.isBlank()) {
            return null;
        }

        String trimmed = candidate.trim();
        if (!trimmed.startsWith("/") || trimmed.startsWith("//")) {
            return null;
        }

        try {
            URI candidateUri = URI.create(trimmed);
            if (candidateUri.isAbsolute() || candidateUri.getHost() != null) {
                return null;
            }
            return trimmed;
        } catch (Exception e) {
            return null;
        }
    }
}
