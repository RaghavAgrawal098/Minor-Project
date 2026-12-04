package com.kyro.auth;

import com.kyro.auth.dto.AuthDtos.*;
import com.kyro.common.ApiException;
import com.kyro.config.SecurityConfig;
import com.kyro.security.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /** The SPA calls this once (and after logout / on CSRF failure) and sends the token back as X-CSRFToken. */
    @GetMapping("/csrf")
    public CsrfResponse csrf(HttpServletRequest request) {
        Object attr = request.getAttribute(CsrfToken.class.getName());
        if (!(attr instanceof CsrfToken token)) throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "CSRF token unavailable.");
        return new CsrfResponse(token.getToken(), SecurityConfig.CSRF_HEADER);
    }

    /** Returns the user, or {"twoFactorRequired": true} when a TOTP code must follow via /2fa/verify. */
    @PostMapping("/login")
    public Object login(@Valid @RequestBody LoginRequest req, HttpServletRequest request) {
        return authService.login(req, request);
    }

    @PostMapping("/2fa/verify")
    public UserResponse verifySecondFactor(@Valid @RequestBody TwoFactorCodeRequest req, HttpServletRequest request) {
        return authService.verifySecondFactor(req, request);
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse register(@Valid @RequestBody RegisterRequest req, HttpServletRequest request) {
        return authService.register(req, request);
    }

    @PostMapping("/verify-email")
    public MessageResponse verifyEmail(@Valid @RequestBody TokenRequest req) {
        return authService.verifyEmail(req);
    }

    @PostMapping("/resend-verification")
    public MessageResponse resend(@Valid @RequestBody EmailRequest req, HttpServletRequest request) {
        return authService.resendVerification(req, request);
    }

    @PostMapping("/forgot-password")
    public MessageResponse forgot(@Valid @RequestBody EmailRequest req, HttpServletRequest request) {
        return authService.forgotPassword(req, request);
    }

    @PostMapping("/reset-password")
    public MessageResponse reset(@Valid @RequestBody ResetPasswordRequest req) {
        return authService.resetPassword(req);
    }

    @PostMapping("/logout")
    public MessageResponse logout(@AuthenticationPrincipal SessionUser me, HttpServletRequest request) {
        authService.logout(me, request);
        return new MessageResponse("Logged out successfully");
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal SessionUser me) {
        if (me == null) throw ApiException.unauthorized("Not authenticated");
        return authService.me(me);
    }
}
