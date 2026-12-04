package com.kyro.auth;

import com.kyro.audit.AuditService;
import com.kyro.auth.dto.AuthDtos.*;
import com.kyro.common.ApiException;
import com.kyro.common.Texts;
import com.kyro.proctoring.BiometricDataService;
import com.kyro.security.SecretBox;
import com.kyro.security.SessionService;
import com.kyro.security.SessionUser;
import com.kyro.security.Totp;
import com.kyro.storage.StorageService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final SessionService sessions;
    private final StorageService storage;
    private final BiometricDataService biometrics;
    private final SecretBox secretBox;
    private final AuthService authService;
    private final AuditService audit;
    private final Clock clock;
    @Value("${kyro.features.totp:false}")
    private boolean totpFeature;

    private User load(SessionUser me) {
        return users.findById(me.id()).filter(u -> !u.isDeleted()).orElseThrow(() -> ApiException.unauthorized("Not authenticated"));
    }

    private void requirePassword(User u, String password) {
        if (!passwordEncoder.matches(password, u.getPasswordHash())) throw ApiException.badRequest("Your current password is incorrect.");
    }

    @Transactional
    public UserResponse update(SessionUser me, ProfileUpdateRequest req) {
        User u = load(me);
        u.setName(req.name().trim());
        audit.log(AuditService.PROFILE_UPDATED, u.getId(), u.getInstitutionId(), "user", u.getId());
        return authService.toResponse(u);
    }

    @Transactional
    public UserResponse uploadAvatar(SessionUser me, byte[] bytes, String contentType) {
        User u = load(me);
        String ext = contentType.endsWith("png") ? "png" : contentType.endsWith("webp") ? "webp" : "jpg";
        String path = "avatars/" + u.getInstitutionId() + "/" + u.getId() + "-" + Texts.randomToken(6) + "." + ext;
        storage.upload(path, bytes, contentType);
        if (u.getAvatarPath() != null) storage.delete(List.of(u.getAvatarPath()));
        u.setAvatarPath(path);
        return authService.toResponse(u);
    }

    @Transactional
    public UserResponse removeAvatar(SessionUser me) {
        User u = load(me);
        if (u.getAvatarPath() != null) storage.delete(List.of(u.getAvatarPath()));
        u.setAvatarPath(null);
        return authService.toResponse(u);
    }

    @Transactional(readOnly = true)
    public String avatarUrl(SessionUser me) {
        User u = load(me);
        if (u.getAvatarPath() == null) throw ApiException.notFound("Avatar");
        return storage.signedUrl(u.getAvatarPath(), 600);
    }

    @Transactional
    public MessageResponse changePassword(SessionUser me, ChangePasswordRequest req, HttpServletRequest request) {
        User u = load(me);
        requirePassword(u, req.currentPassword());
        String pw = passwordPolicy.problem(req.newPassword(), u.getEmail());
        if (pw != null) throw ApiException.validation(pw, Map.of("newPassword", pw));
        u.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        u.setPasswordChangedAt(OffsetDateTime.now(clock));
        int revoked = sessions.revokeAll(u.getId(), request);
        audit.log(AuditService.PASSWORD_CHANGED, u.getId(), u.getInstitutionId(), "user", u.getId(), Map.of("other_sessions_revoked", revoked));
        return new MessageResponse("Password changed. Other devices were signed out.");
    }

    public List<SessionResponse> sessions(SessionUser me, HttpServletRequest request) {
        return sessions.list(me.id(), request).stream()
                .map(s -> new SessionResponse(s.id(), s.createdAt(), s.lastAccessedAt(), s.ipAddress(), s.userAgent(), s.current())).toList();
    }

    @Transactional
    public void revokeSession(SessionUser me, String id) {
        if (!sessions.revoke(me.id(), id)) throw ApiException.notFound("Session");
        audit.log(AuditService.SESSION_REVOKED, me.id(), me.institutionId(), "user", me.id());
    }

    @Transactional
    public MessageResponse revokeOthers(SessionUser me, HttpServletRequest request) {
        int n = sessions.revokeAll(me.id(), request);
        audit.log(AuditService.SESSION_REVOKED, me.id(), me.institutionId(), "user", me.id(), Map.of("count", n));
        return new MessageResponse("Signed out " + n + " other session(s).");
    }

    /**
     * Deletes the account: biometric data is wiped, personal data is anonymised (attempt records stay for the
     * institution's academic record but no longer identify the person), all sessions are revoked.
     */
    @Transactional
    public MessageResponse deleteAccount(SessionUser me, DeleteAccountRequest req, HttpServletRequest request) {
        User u = load(me);
        requirePassword(u, req.password());
        if (User.ROLE_ADMIN.equals(u.getRole()) && users.countByInstitutionIdAndRoleAndActiveTrue(u.getInstitutionId(), User.ROLE_ADMIN) <= 1) {
            throw ApiException.conflict("You are the last administrator of your institution. Appoint another admin first.");
        }
        int biometric = biometrics.deleteAllForUser(u.getId());
        if (u.getAvatarPath() != null) storage.delete(List.of(u.getAvatarPath()));
        u.setAvatarPath(null);
        u.setName("Deleted user");
        u.setEmail("deleted-" + u.getId() + "-" + Texts.randomToken(6).toLowerCase() + "@deleted.invalid");
        u.setPasswordHash(passwordEncoder.encode(Texts.randomToken(24)));
        u.setTotpEnabled(false);
        u.setTotpSecret(null);
        u.setActive(false);
        u.setDeletedAt(OffsetDateTime.now(clock));
        sessions.revokeAll(u.getId(), null);
        sessions.logout(request);
        audit.log(AuditService.ACCOUNT_DELETED, u.getId(), u.getInstitutionId(), "user", u.getId(), Map.of("biometric_items_deleted", biometric));
        return new MessageResponse("Your account was deleted.");
    }

    // ------------------------------------------------------------- 2FA (feature-flagged, staff only)

    private User requireTotpEligible(SessionUser me) {
        if (!totpFeature) throw ApiException.notFound("Two-factor authentication");
        if (me.isStudent()) throw ApiException.forbidden("Two-factor authentication is available for teachers and admins.");
        return load(me);
    }

    @Transactional
    public TwoFactorSetupResponse setupTotp(SessionUser me) {
        User u = requireTotpEligible(me);
        if (u.isTotpEnabled()) throw ApiException.conflict("Two-factor authentication is already enabled.");
        String secret = Totp.newSecret();
        u.setTotpSecret(secretBox.encrypt(secret));
        return new TwoFactorSetupResponse(secret, Totp.otpauthUrl("KYRO", u.getEmail(), secret));
    }

    @Transactional
    public MessageResponse enableTotp(SessionUser me, TwoFactorCodeRequest req) {
        User u = requireTotpEligible(me);
        if (u.getTotpSecret() == null) throw ApiException.badRequest("Start the setup first.");
        if (!Totp.verify(secretBox.decrypt(u.getTotpSecret()), req.code(), clock.millis() / 1000)) throw ApiException.badRequest("That code is not valid.");
        u.setTotpEnabled(true);
        audit.log(AuditService.TWO_FACTOR_ENABLED, u.getId(), u.getInstitutionId(), "user", u.getId());
        return new MessageResponse("Two-factor authentication enabled.");
    }

    @Transactional
    public MessageResponse disableTotp(SessionUser me, TwoFactorCodeRequest req) {
        User u = requireTotpEligible(me);
        if (!u.isTotpEnabled()) throw ApiException.badRequest("Two-factor authentication is not enabled.");
        if (!Totp.verify(secretBox.decrypt(u.getTotpSecret()), req.code(), clock.millis() / 1000)) throw ApiException.badRequest("That code is not valid.");
        u.setTotpEnabled(false);
        u.setTotpSecret(null);
        audit.log(AuditService.TWO_FACTOR_DISABLED, u.getId(), u.getInstitutionId(), "user", u.getId());
        return new MessageResponse("Two-factor authentication disabled.");
    }
}
