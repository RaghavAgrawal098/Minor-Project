package com.kyro.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDtos {
    private AuthDtos() {}

    public record CsrfResponse(String token, String headerName) {}

    public record LoginRequest(
            @NotBlank(message = "Email is required.") @Size(max = 254) String email,
            @NotBlank(message = "Password is required.") @Size(max = 128) String password) {}

    public record RegisterRequest(
            @NotBlank(message = "Name is required.") @Size(min = 2, max = 120, message = "Name must be between 2 and 120 characters.") String name,
            @NotBlank(message = "Email is required.") @Email(message = "Please enter a valid email address.") @Size(max = 254) String email,
            @NotBlank(message = "Password is required.") @Size(max = 128) String password,
            @Size(max = 128) String confirmPassword,
            @NotBlank(message = "Invite code is required.") @Size(max = 40) String inviteCode) {}

    public record TokenRequest(@NotBlank @Size(max = 200) String token) {}

    public record EmailRequest(@NotBlank @Email @Size(max = 254) String email) {}

    public record ResetPasswordRequest(@NotBlank @Size(max = 200) String token, @NotBlank @Size(max = 128) String password) {}

    public record TwoFactorCodeRequest(@NotBlank @Pattern(regexp = "\\d{6}", message = "Enter the 6-digit code.") String code) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record UserResponse(Long id, String name, String email, String role, Long institutionId, String institutionName,
                               String avatarUrl, boolean twoFactorEnabled, boolean emailVerified, String approvalStatus) {}

    public record TwoFactorChallenge(boolean twoFactorRequired) {}

    public record MessageResponse(String message) {}

    public record ProfileUpdateRequest(@NotBlank @Size(min = 2, max = 120) String name) {}

    public record ChangePasswordRequest(@NotBlank @Size(max = 128) String currentPassword, @NotBlank @Size(max = 128) String newPassword) {}

    public record DeleteAccountRequest(@NotBlank @Size(max = 128) String password) {}

    public record TwoFactorSetupResponse(String secret, String otpauthUrl) {}

    public record SessionResponse(String id, Instant createdAt, Instant lastAccessedAt, String ipAddress, String userAgent, boolean current) {}
}
