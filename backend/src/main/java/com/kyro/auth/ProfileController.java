package com.kyro.auth;

import com.kyro.auth.dto.AuthDtos.*;
import com.kyro.common.ApiException;
import com.kyro.common.uploads.UploadValidator;
import com.kyro.security.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profile;
    private final AuthService auth;
    private final UploadValidator uploads;

    @GetMapping
    public UserResponse get(@AuthenticationPrincipal SessionUser me) {
        return auth.me(me);
    }

    @PutMapping
    public UserResponse update(@AuthenticationPrincipal SessionUser me, @Valid @RequestBody ProfileUpdateRequest req) {
        return profile.update(me, req);
    }

    @PostMapping("/avatar")
    public UserResponse uploadAvatar(@AuthenticationPrincipal SessionUser me, @RequestParam("file") MultipartFile file) {
        String type = uploads.requireImage(file);
        try {
            return profile.uploadAvatar(me, file.getBytes(), type);
        } catch (IOException e) {
            throw ApiException.badRequest("Could not read the image.");
        }
    }

    /** Redirects to a short-lived signed URL of the caller's avatar in the private bucket. */
    @GetMapping("/avatar")
    public ResponseEntity<Void> avatar(@AuthenticationPrincipal SessionUser me) {
        return ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.LOCATION, profile.avatarUrl(me))
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=300").build();
    }

    @DeleteMapping("/avatar")
    public UserResponse removeAvatar(@AuthenticationPrincipal SessionUser me) {
        return profile.removeAvatar(me);
    }

    @PostMapping("/password")
    public MessageResponse changePassword(@AuthenticationPrincipal SessionUser me, @Valid @RequestBody ChangePasswordRequest req, HttpServletRequest request) {
        return profile.changePassword(me, req, request);
    }

    @GetMapping("/sessions")
    public List<SessionResponse> sessions(@AuthenticationPrincipal SessionUser me, HttpServletRequest request) {
        return profile.sessions(me, request);
    }

    @DeleteMapping("/sessions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@AuthenticationPrincipal SessionUser me, @PathVariable String id) {
        profile.revokeSession(me, id);
    }

    @PostMapping("/sessions/revoke-others")
    public MessageResponse revokeOthers(@AuthenticationPrincipal SessionUser me, HttpServletRequest request) {
        return profile.revokeOthers(me, request);
    }

    @DeleteMapping
    public MessageResponse delete(@AuthenticationPrincipal SessionUser me, @Valid @RequestBody DeleteAccountRequest req, HttpServletRequest request) {
        return profile.deleteAccount(me, req, request);
    }

    @PostMapping("/2fa/setup")
    public TwoFactorSetupResponse setup2fa(@AuthenticationPrincipal SessionUser me) {
        return profile.setupTotp(me);
    }

    @PostMapping("/2fa/enable")
    public MessageResponse enable2fa(@AuthenticationPrincipal SessionUser me, @Valid @RequestBody TwoFactorCodeRequest req) {
        return profile.enableTotp(me, req);
    }

    @PostMapping("/2fa/disable")
    public MessageResponse disable2fa(@AuthenticationPrincipal SessionUser me, @Valid @RequestBody TwoFactorCodeRequest req) {
        return profile.disableTotp(me, req);
    }
}
