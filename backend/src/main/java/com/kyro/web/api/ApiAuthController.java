package com.kyro.web.api;

import com.kyro.model.Institution;
import com.kyro.model.User;
import com.kyro.repository.InstitutionRepository;
import com.kyro.repository.UserRepository;
import com.kyro.security.UserPrincipal;
import com.kyro.service.AuditService;
import com.kyro.service.PasswordPolicyService;
import com.kyro.service.RateLimiterService;
import com.kyro.web.dto.LoginForm;
import com.kyro.web.dto.RegistrationForm;
import com.kyro.web.interceptor.RateLimitFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class ApiAuthController {

    private final UserRepository userRepository;
    private final InstitutionRepository institutionRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicyService passwordPolicyService;
    private final AuditService auditService;
    private final RateLimiterService rateLimiterService;
    private final RateLimitFilter rateLimitFilter;

    /**
     * The React app calls this once (and again after logout / on CSRF failure) to obtain the
     * session-bound CSRF token, which it then sends back in the X-CSRFToken header.
     * The token is placed on the request by the CSRF handler configured in SecurityConfig.
     */
    @GetMapping("/csrf")
    public ResponseEntity<?> csrf(HttpServletRequest request) {
        Object attr = request.getAttribute(CsrfToken.class.getName());
        if (!(attr instanceof CsrfToken token)) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", "CSRF token unavailable."));
        }
        return ResponseEntity.ok(Map.of("token", token.getToken(), "headerName", "X-CSRFToken"));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginForm form, HttpServletRequest request) {
        String ip = rateLimitFilter.getClientIp(request);
        if (!rateLimiterService.allowLoginIp(ip) || !rateLimiterService.allowLoginAccount(ip, form.getEmail())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of("error", "Too many attempts. Please wait and try again."));
        }

        Optional<User> userOpt = userRepository.findByEmail(form.getEmail().trim().toLowerCase());
        if (userOpt.isEmpty() || !passwordEncoder.matches(form.getPassword(), userOpt.get().getPasswordHash())) {
            auditService.logAction(AuditService.LOGIN_FAILED);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", "Invalid email or password."));
        }

        User user = userOpt.get();
        if (!user.isActive()) {
            auditService.logAction(AuditService.LOGIN_BLOCKED_INACTIVE, user.getId());
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Account is inactive."));
        }

        startSession(user, request);
        auditService.logAction(AuditService.LOGIN_SUCCESS, user.getId());
        return ResponseEntity.ok(userDto(user));
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegistrationForm form, HttpServletRequest request) {
        String ip = rateLimitFilter.getClientIp(request);
        if (!rateLimiterService.allowRegisterIp(ip)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of("error", "Too many attempts. Please wait and try again."));
        }

        if (!"student".equals(form.getRole()) && !"teacher".equals(form.getRole())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", "Invalid role selection."));
        }

        if (!form.getPassword().equals(form.getConfirmPassword())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", "Passwords must match."));
        }

        String pwProblem = passwordPolicyService.validatePassword(form.getPassword(), form.getEmail());
        if (pwProblem != null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", pwProblem));
        }

        String cleanEmail = form.getEmail().trim().toLowerCase();
        if (userRepository.findByEmail(cleanEmail).isPresent()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", "An account with that email already exists."));
        }

        Institution inst = institutionRepository.findFirstByOrderByIdAsc()
                .orElseGet(() -> institutionRepository.save(new Institution("Default Institution")));

        User user = new User(inst.getId(), form.getName().trim(), cleanEmail, form.getRole());
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        User saved;
        try {
            saved = userRepository.save(user);
        } catch (DataIntegrityViolationException ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", "An account with that email already exists."));
        }

        auditService.logAction(AuditService.REGISTER, saved.getId(), false, inst.getId(), "user", saved.getId(), null);

        // Sign the new user in so the SPA is immediately authenticated.
        startSession(saved, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(userDto(saved));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletRequest request, @AuthenticationPrincipal UserPrincipal principal) {
        if (principal != null) {
            auditService.logAction(AuditService.LOGOUT, principal.getId());
        }
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(@AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Not authenticated"));
        }
        return ResponseEntity.ok(userDto(principal.getUser()));
    }

    private void startSession(User user, HttpServletRequest request) {
        if (request.getSession(false) != null) {
            request.changeSessionId(); // prevent session fixation; the CSRF token stays in the session
        }
        UserPrincipal principal = new UserPrincipal(user);
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities()
        );
        SecurityContext sc = SecurityContextHolder.createEmptyContext();
        sc.setAuthentication(auth);
        SecurityContextHolder.setContext(sc);
        request.getSession().setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, sc);
    }

    private Map<String, Object> userDto(User u) {
        return Map.of(
                "id", u.getId(),
                "name", u.getName(),
                "email", u.getEmail(),
                "role", u.getRole()
        );
    }
}
