package com.kyro.web.controller;

import com.kyro.model.Institution;
import com.kyro.model.User;
import com.kyro.repository.InstitutionRepository;
import com.kyro.repository.UserRepository;
import com.kyro.security.UserPrincipal;
import com.kyro.service.AuditService;
import com.kyro.service.PasswordPolicyService;
import com.kyro.web.dto.LoginForm;
import com.kyro.web.dto.RegistrationForm;
import com.kyro.web.helper.FlashService;
import com.kyro.web.helper.SafeRedirectHelper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;

@Controller
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserRepository userRepository;
    private final InstitutionRepository institutionRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicyService passwordPolicyService;
    private final AuditService auditService;
    private final FlashService flashService;
    private final SafeRedirectHelper safeRedirectHelper;

    private static final String DUMMY_HASH = "$2a$10$wT0vA9x98iA4ZqFjS3bO5u7U6e8B9A0C1D2E3F4G5H6I7J8K9L0M.";
    private static final Set<String> PUBLIC_ROLES = Set.of(User.ROLE_STUDENT, User.ROLE_TEACHER);

    @GetMapping("/register")
    public String showRegister(@RequestParam(value = "next", required = false) String next,
                               HttpServletRequest request,
                               Model model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof UserPrincipal principal) {
            String safeNext = safeRedirectHelper.safeNextUrl(next, request);
            return "redirect:" + (safeNext != null ? safeNext : principal.getDashboardEndpoint());
        }

        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new RegistrationForm());
        }
        model.addAttribute("next_url", safeRedirectHelper.safeNextUrl(next, request));
        return "auth/register";
    }

    @PostMapping("/register")
    public String handleRegister(@ModelAttribute("form") @Valid RegistrationForm form,
                                 BindingResult bindingResult,
                                 @RequestParam(value = "next", required = false) String next,
                                 HttpServletRequest request,
                                 HttpServletResponse response,
                                 Model model) {
        String safeNext = safeRedirectHelper.safeNextUrl(next, request);
        model.addAttribute("next_url", safeNext);

        if (!PUBLIC_ROLES.contains(form.getRole())) {
            bindingResult.rejectValue("role", "error.role", "Unable to register with those details.");
            return "auth/register";
        }

        String passwordProblem = passwordPolicyService.passwordProblem(form.getPassword(), form.getEmail());
        if (passwordProblem != null) {
            bindingResult.rejectValue("password", "error.password", passwordProblem);
        }

        if (form.getPassword() != null && !form.getPassword().equals(form.getConfirmPassword())) {
            bindingResult.rejectValue("confirmPassword", "error.confirmPassword", "Passwords must match.");
        }

        if (bindingResult.hasErrors()) {
            return "auth/register";
        }

        String email = form.getEmail().trim().toLowerCase();
        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            flashService.addFlash(request, "Unable to register with those details.", "error");
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return "auth/register";
        }

        Optional<Institution> instOpt = institutionRepository.findFirstByOrderByIdAsc();
        if (instOpt.isEmpty()) {
            flashService.addFlash(request, "Registration is not available yet. Please try again later.", "error");
            response.setStatus(503);
            return "auth/register";
        }

        User user = new User(instOpt.get().getId(), form.getName().trim(), email, form.getRole());
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));

        try {
            User saved = userRepository.saveAndFlush(user);
            auditService.logAction(AuditService.REGISTER, saved.getId(), false, instOpt.get().getId(), "user", saved.getId(), null);
        } catch (DataIntegrityViolationException ex) {
            flashService.addFlash(request, "Unable to register with those details.", "error");
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return "auth/register";
        }

        flashService.addFlash(request, "Account created successfully. You can now sign in.", "success");
        return "redirect:/auth/login" + (safeNext != null ? "?next=" + safeNext : "");
    }

    @GetMapping("/login")
    public String showLogin(@RequestParam(value = "next", required = false) String next,
                            HttpServletRequest request,
                            Model model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof UserPrincipal principal) {
            String safeNext = safeRedirectHelper.safeNextUrl(next, request);
            return "redirect:" + (safeNext != null ? safeNext : principal.getDashboardEndpoint());
        }

        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new LoginForm());
        }
        model.addAttribute("next_url", safeRedirectHelper.safeNextUrl(next, request));
        return "auth/login";
    }

    @PostMapping("/login")
    public String handleLogin(@ModelAttribute("form") @Valid LoginForm form,
                              BindingResult bindingResult,
                              @RequestParam(value = "next", required = false) String next,
                              HttpServletRequest request,
                              HttpServletResponse response,
                              Model model) {
        String candidateNext = next != null && !next.isBlank() ? next : request.getParameter("next");
        String safeNext = safeRedirectHelper.safeNextUrl(candidateNext, request);
        model.addAttribute("next_url", safeNext);

        if (bindingResult.hasErrors()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return "auth/login";
        }

        String email = form.getEmail().trim().toLowerCase();
        Optional<User> userOpt = userRepository.findByEmailIgnoreCase(email);

        if (userOpt.isEmpty()) {
            passwordEncoder.matches(form.getPassword(), DUMMY_HASH);
            auditService.logAction(AuditService.LOGIN_FAILED);
            flashService.addFlash(request, "Invalid email or password.", "error");
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return "auth/login";
        }

        User user = userOpt.get();
        if (!passwordEncoder.matches(form.getPassword(), user.getPasswordHash())) {
            auditService.logAction(AuditService.LOGIN_FAILED, user.getId());
            flashService.addFlash(request, "Invalid email or password.", "error");
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return "auth/login";
        }

        if (!user.isActive()) {
            auditService.logAction(AuditService.LOGIN_BLOCKED_INACTIVE, user.getId());
            flashService.addFlash(request, "This account is currently inactive.", "error");
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return "auth/login";
        }

        request.changeSessionId();
        UserPrincipal principal = new UserPrincipal(user);
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        request.getSession().setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);

        user.setLastLoginAt(OffsetDateTime.now(ZoneOffset.UTC));
        userRepository.save(user);

        auditService.logAction(AuditService.LOGIN_SUCCESS, user.getId(), false, user.getInstitutionId(), "user", user.getId(), null);
        flashService.addFlash(request, "Welcome back!", "success");

        String target = safeNext != null ? safeNext : user.getDashboardEndpoint();
        return "redirect:" + target;
    }

    @GetMapping("/logout")
    public void getLogout() {
        throw new ResponseStatusException(HttpStatus.METHOD_NOT_ALLOWED, "Method Not Allowed");
    }

    @PostMapping("/logout")
    public String handleLogout(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
            auditService.logAction(AuditService.LOGOUT, principal.getId());
        }

        SecurityContextHolder.clearContext();
        if (request.getSession(false) != null) {
            request.getSession(false).invalidate();
        }

        flashService.addFlash(request, "You have been signed out.", "success");
        return "redirect:/auth/login";
    }
}
