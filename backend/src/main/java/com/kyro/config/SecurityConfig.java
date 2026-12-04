package com.kyro.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kyro.audit.AuditService;
import com.kyro.common.ApiError;
import com.kyro.security.OriginCheckFilter;
import com.kyro.security.SessionUser;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import java.io.IOException;

/**
 * JSON-only API security: session cookie (persisted by spring-session-jdbc) + CSRF header X-CSRFToken.
 * No redirects, no HTML error views.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    public static final String CSRF_HEADER = "X-CSRFToken";

    private final AuditService auditService;
    private final OriginCheckFilter originCheckFilter;
    private final ObjectMapper objectMapper;
    private final boolean openApiEnabled;

    public SecurityConfig(AuditService auditService, OriginCheckFilter originCheckFilter, ObjectMapper objectMapper,
                          @Value("${springdoc.api-docs.enabled:false}") boolean openApiEnabled) {
        this.auditService = auditService;
        this.originCheckFilter = originCheckFilter;
        this.objectMapper = objectMapper;
        this.openApiEnabled = openApiEnabled;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        HttpSessionCsrfTokenRepository csrfRepo = new HttpSessionCsrfTokenRepository();
        csrfRepo.setHeaderName(CSRF_HEADER);
        CsrfTokenRequestAttributeHandler csrfHandler = new CsrfTokenRequestAttributeHandler();
        csrfHandler.setCsrfRequestAttributeName(null); // resolve the token on every request (needed by /api/auth/csrf)

        http
                .csrf(csrf -> csrf.csrfTokenRepository(csrfRepo).csrfTokenRequestHandler(csrfHandler))
                .addFilterBefore(originCheckFilter, UsernamePasswordAuthenticationFilter.class)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .logout(l -> l.disable())
                .requestCache(c -> c.disable())
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers("/healthz", "/actuator/health", "/actuator/health/**", "/error").permitAll();
                    auth.requestMatchers("/api/auth/csrf", "/api/auth/login", "/api/auth/register", "/api/auth/me",
                            "/api/auth/verify-email", "/api/auth/resend-verification", "/api/auth/forgot-password",
                            "/api/auth/reset-password", "/api/auth/2fa/verify").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/public/**").permitAll();
                    if (openApiEnabled) auth.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                    auth.requestMatchers("/api/student/**").hasRole("STUDENT");
                    auth.requestMatchers("/api/teacher/**").hasAnyRole("TEACHER", "ADMIN");
                    auth.requestMatchers("/api/admin/**").hasRole("ADMIN");
                    auth.anyRequest().authenticated();
                })
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, e) ->
                                writeJson(res, HttpStatus.UNAUTHORIZED, "Authentication required."))
                        .accessDeniedHandler((req, res, e) -> {
                            if (e instanceof CsrfException) {
                                // 400 + this exact message lets the SPA refresh its token and retry once.
                                writeJson(res, HttpStatus.BAD_REQUEST, "CSRF token invalid");
                                return;
                            }
                            Authentication a = SecurityContextHolder.getContext().getAuthentication();
                            if (a != null && a.getPrincipal() instanceof SessionUser u) {
                                auditService.log(AuditService.ACCESS_DENIED, u.id(), u.institutionId(), "path", null,
                                        java.util.Map.of("path", req.getRequestURI()));
                            }
                            writeJson(res, HttpStatus.FORBIDDEN, "You do not have access to this resource.");
                        }))
                .headers(h -> h
                        .contentTypeOptions(Customizer.withDefaults())
                        .frameOptions(f -> f.deny())
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                        .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicy(p -> p.policy("camera=(self), microphone=(), geolocation=()")));
        return http.build();
    }

    private void writeJson(HttpServletResponse res, HttpStatus status, String message) throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(res.getOutputStream(), ApiError.of(status, message));
    }
}
