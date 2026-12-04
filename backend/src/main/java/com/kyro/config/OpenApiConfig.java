package com.kyro.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Only active when OPENAPI_ENABLED=true (dev/staging). Never enable on production. */
@Configuration
@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true")
public class OpenApiConfig {
    @Bean
    public OpenAPI kyroOpenApi() {
        return new OpenAPI().info(new Info().title("KYRO API").version("v1")
                .description("Session cookie + X-CSRFToken header. GET /api/auth/csrf first."));
    }
}
