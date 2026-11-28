package com.kyro.web.helper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component("publicUrlHelper")
public class PublicUrlHelper {

    @Value("${kyro.public-base-url:}")
    private String publicBaseUrl;

    public String url(String path) {
        if (publicBaseUrl != null && !publicBaseUrl.isBlank()) {
            String base = publicBaseUrl.replaceAll("/+$", "");
            String rel = path.startsWith("/") ? path : "/" + path;
            return base + rel;
        }
        return path;
    }

    public String joinUrl(String code) {
        return url("/join/" + code);
    }

    public String publicUrl(String endpoint, Object code) {
        return url("/join/" + code);
    }
}
