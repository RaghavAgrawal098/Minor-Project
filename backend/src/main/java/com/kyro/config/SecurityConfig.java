package com.kyro.config;

import com.kyro.security.UserPrincipal;
import com.kyro.service.AuditService;
import com.kyro.web.interceptor.OriginCheckFilter;
import com.kyro.web.interceptor.RateLimitFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.*;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final AuditService auditService;
    private final OriginCheckFilter originCheckFilter;
    private final RateLimitFilter rateLimitFilter;

    @Bean
    public PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        HttpSessionCsrfTokenRepository csrfRepo = new HttpSessionCsrfTokenRepository();
        csrfRepo.setHeaderName("X-CSRFToken");
        csrfRepo.setParameterName("csrf_token");

        CsrfTokenRequestHandler csrfHandler = new CsrfTokenRequestHandler() {
            @Override
            public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> deferred) {
                CsrfToken csrfToken = deferred.get();
                request.setAttribute(CsrfToken.class.getName(), csrfToken);
                request.setAttribute("_csrf", csrfToken);
                if (csrfToken != null) request.setAttribute("csrf_token", csrfToken.getToken());
            }

            @Override
            public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
                String token = request.getHeader("X-CSRFToken");
                if (token == null || token.isBlank()) token = request.getHeader("X-CSRF-TOKEN");
                if (token == null || token.isBlank()) token = request.getParameter("csrf_token");
                if (token == null || token.isBlank()) token = request.getParameter("_csrf");
                return token;
            }
        };

        http
                .csrf(csrf -> csrf.csrfTokenRepository(csrfRepo).csrfTokenRequestHandler(csrfHandler))
                .addFilterBefore(originCheckFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/healthz", "/join/**").permitAll()
                        .requestMatchers("/auth/login", "/auth/register", "/api/auth/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/logout").authenticated()
                        .requestMatchers("/static/**", "/error", "/error/**").permitAll()
                        .requestMatchers("/student/**", "/api/student/**").hasRole("STUDENT")
                        .requestMatchers("/teacher/**", "/api/teacher/**").hasAnyRole("TEACHER", "ADMIN")
                        .requestMatchers("/dashboard/admin", "/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(customAuthenticationEntryPoint())
                        .accessDeniedHandler(customAccessDeniedHandler())
                )
                .headers(headers -> headers
                        .contentTypeOptions(Customizer.withDefaults())
                        .frameOptions(frame -> frame.deny())
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; style-src 'self'; script-src 'self'; img-src 'self' data:; font-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'"
                        ))
                        .referrerPolicy(ref -> ref.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicy(perm -> perm.policy("camera=(self), microphone=(self), geolocation=()"))
                );

        return http.build();
    }

    private AuthenticationEntryPoint customAuthenticationEntryPoint() {
        return (request, response, authException) -> {
            String uri = request.getRequestURI();
            if (uri.startsWith("/api/")) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json");
                response.getWriter().write("{\"error\":\"Unauthorized\"}");
                return;
            }
            String query = request.getQueryString();
            String target = query != null && !query.isBlank() ? uri + "?" + query : uri;
            response.sendRedirect("/auth/login?next=" + URLEncoder.encode(target, StandardCharsets.UTF_8));
        };
    }

    private AccessDeniedHandler customAccessDeniedHandler() {
        return (request, response, accessDeniedException) -> {
            boolean isApi = request.getRequestURI().startsWith("/api/");
            if (accessDeniedException instanceof CsrfException) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                if (isApi) {
                    response.setContentType("application/json");
                    response.getWriter().write("{\"error\":\"Bad Request\",\"message\":\"CSRF token invalid\"}");
                } else {
                    request.getRequestDispatcher("/error/400").forward(request, response);
                }
                return;
            }
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof UserPrincipal principal) {
                auditService.logAction(AuditService.ACCESS_DENIED, principal.getId());
            }
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            if (isApi) {
                response.setContentType("application/json");
                response.getWriter().write("{\"error\":\"Forbidden\"}");
            } else {
                request.getRequestDispatcher("/error/403").forward(request, response);
            }
        };
    }
}
