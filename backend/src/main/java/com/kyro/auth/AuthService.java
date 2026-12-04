package com.kyro.auth;

import com.kyro.admin.Institution;
import com.kyro.admin.InstitutionRepository;
import com.kyro.admin.InviteCode;
import com.kyro.admin.InviteCodeRepository;
import com.kyro.audit.AuditService;
import com.kyro.auth.dto.AuthDtos.*;
import com.kyro.common.ApiException;
import com.kyro.common.Texts;
import com.kyro.notification.AccountMailer;
import com.kyro.security.*;
import com.kyro.security.RateLimiterService.Bucket;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {

    public static final String GENERIC_LOGIN_ERROR = "Invalid email or password.";
    public static final String REGISTER_MESSAGE = "Check your inbox: we sent a link to verify your email address.";
    public static final String FORGOT_MESSAGE = "If an account exists for that email, we sent a password reset link.";
    static final Duration VERIFY_TTL = Duration.ofHours(48);
    static final Duration RESET_TTL = Duration.ofHours(1);
    static final String PENDING_2FA = "kyro.2fa.pendingUserId";
    static final String PENDING_2FA_AT = "kyro.2fa.pendingAt";

    private final UserRepository users;
    private final InstitutionRepository institutions;
    private final InviteCodeRepository inviteCodes;
    private final EmailVerificationTokenRepository verifyTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final AuditService audit;
    private final RateLimiterService rateLimiter;
    private final ClientIpResolver ipResolver;
    private final SessionService sessionService;
    private final LockoutService lockout;
    private final AccountMailer mail;
    private final SecretBox secretBox;
    private final Clock clock;
    @Value("${kyro.features.totp:false}")
    private boolean totpFeature;

    private OffsetDateTime now() { return OffsetDateTime.now(clock); }

    // ------------------------------------------------------------------ login

    @Transactional
    public Object login(LoginRequest req, HttpServletRequest request) {
        String ip = ipResolver.resolve(request);
        String email = Texts.normalizeEmail(req.email());
        if (!rateLimiter.allow(Bucket.LOGIN_IP, ip) || !rateLimiter.allow(Bucket.LOGIN_ACCOUNT, email)) {
            throw ApiException.tooMany("Too many attempts. Please wait and try again.");
        }
        if (lockout.isLocked(email)) {
            audit.log(AuditService.LOGIN_LOCKED, null, null, "login", null, Map.of("email_hash", Texts.sha256Hex(email)));
            throw ApiException.tooMany("Too many attempts. Please wait and try again.");
        }
        User user = users.findByEmailIgnoreCase(email).filter(u -> !u.isDeleted()).orElse(null);
        boolean ok = user != null ? passwordEncoder.matches(req.password(), user.getPasswordHash())
                : dummyCheck(req.password());
        if (!ok) {
            lockout.recordFailure(email);
            audit.log(AuditService.LOGIN_FAILED, user != null ? user.getId() : null, user != null ? user.getInstitutionId() : null, "user",
                    user != null ? user.getId() : null);
            throw ApiException.badRequest(GENERIC_LOGIN_ERROR);
        }
        lockout.reset(email);
        // The password is correct from here on, so revealing the account state is not enumeration.
        if (!user.isEmailVerified()) throw new ApiException(HttpStatus.FORBIDDEN, "Please verify your email address first. Check your inbox or request a new link.");
        if (User.PENDING.equals(user.getApprovalStatus())) throw ApiException.forbidden("Your account is waiting for administrator approval.");
        if (!user.canSignIn()) throw ApiException.forbidden("This account is inactive. Contact your administrator.");

        if (totpFeature && user.isTotpEnabled() && !User.ROLE_STUDENT.equals(user.getRole())) {
            HttpSession s = request.getSession(true);
            request.changeSessionId();
            s = request.getSession(true);
            s.setAttribute(PENDING_2FA, user.getId());
            s.setAttribute(PENDING_2FA_AT, clock.millis());
            return new TwoFactorChallenge(true);
        }
        return completeLogin(user, request);
    }

    private volatile String dummyHash;

    /** Spend the same BCrypt time for unknown emails (timing-based enumeration defence). */
    private boolean dummyCheck(String password) {
        if (dummyHash == null) dummyHash = passwordEncoder.encode(Texts.randomToken(16));
        passwordEncoder.matches(password, dummyHash);
        return false;
    }

    @Transactional
    public UserResponse verifySecondFactor(TwoFactorCodeRequest req, HttpServletRequest request) {
        HttpSession s = request.getSession(false);
        Object uid = s == null ? null : s.getAttribute(PENDING_2FA);
        Object at = s == null ? null : s.getAttribute(PENDING_2FA_AT);
        if (!(uid instanceof Long userId) || !(at instanceof Long started) || clock.millis() - started > 300_000) {
            throw ApiException.unauthorized("Sign in again.");
        }
        if (!rateLimiter.allow(Bucket.TWO_FACTOR, String.valueOf(userId))) throw ApiException.tooMany("Too many attempts. Please wait and try again.");
        User user = users.findById(userId).filter(User::canSignIn).orElseThrow(() -> ApiException.unauthorized("Sign in again."));
        if (!Totp.verify(secretBox.decrypt(user.getTotpSecret()), req.code(), clock.millis() / 1000)) {
            audit.log(AuditService.LOGIN_FAILED, user.getId(), user.getInstitutionId(), "user", user.getId(), Map.of("factor", "totp"));
            throw ApiException.badRequest("That code is not valid.");
        }
        s.removeAttribute(PENDING_2FA);
        s.removeAttribute(PENDING_2FA_AT);
        return completeLogin(user, request);
    }

    private UserResponse completeLogin(User user, HttpServletRequest request) {
        user.setLastLoginAt(now());
        sessionService.startSession(user.toSessionUser(), request);
        audit.log(AuditService.LOGIN_SUCCESS, user.getId(), user.getInstitutionId(), "user", user.getId());
        return toResponse(user);
    }

    public void logout(SessionUser me, HttpServletRequest request) {
        if (me != null) audit.log(AuditService.LOGOUT, me.id(), me.institutionId(), "user", me.id());
        sessionService.logout(request);
    }

    // ------------------------------------------------------------------ registration

    /**
     * Registration needs an invite code: it decides the institution and the role. Teachers start "pending".
     * The response is identical whether or not the email is already registered (no enumeration).
     */
    @Transactional
    public MessageResponse register(RegisterRequest req, HttpServletRequest request) {
        if (!rateLimiter.allow(Bucket.REGISTER_IP, ipResolver.resolve(request))) throw ApiException.tooMany("Too many attempts. Please wait and try again.");
        if (req.confirmPassword() != null && !req.password().equals(req.confirmPassword())) {
            throw ApiException.validation("Passwords must match.", Map.of("confirmPassword", "Passwords must match."));
        }
        String email = Texts.normalizeEmail(req.email());
        String pw = passwordPolicy.problem(req.password(), email);
        if (pw != null) throw ApiException.validation(pw, Map.of("password", pw));

        InviteCode invite = inviteCodes.findForUpdate(req.inviteCode().trim().toUpperCase())
                .filter(c -> c.isUsable(now()))
                .orElseThrow(() -> ApiException.validation("Invalid or expired invite code.", Map.of("inviteCode", "Invalid or expired invite code.")));

        if (users.findByEmailIgnoreCase(email).isPresent()) {
            mail.alreadyRegistered(email);
            return new MessageResponse(REGISTER_MESSAGE);
        }
        User user = new User(invite.getInstitutionId(), req.name().trim(), email, invite.getRole());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setPasswordChangedAt(now());
        user.setApprovalStatus(User.ROLE_TEACHER.equals(invite.getRole()) ? User.PENDING : User.APPROVED);
        user = users.save(user);
        invite.setUseCount(invite.getUseCount() + 1);
        audit.log(AuditService.REGISTER, user.getId(), user.getInstitutionId(), "user", user.getId(), Map.of("role", user.getRole(), "invite_code_id", invite.getId()));
        sendVerification(user);
        return new MessageResponse(REGISTER_MESSAGE);
    }

    void sendVerification(User user) {
        verifyTokens.invalidateAll(user.getId(), now());
        String raw = Texts.randomToken(32);
        EmailVerificationToken t = new EmailVerificationToken();
        t.setUserId(user.getId());
        t.setTokenHash(Texts.sha256Hex(raw));
        t.setCreatedAt(now());
        t.setExpiresAt(now().plus(VERIFY_TTL));
        verifyTokens.save(t);
        mail.verifyEmail(user.getEmail(), user.getName(), raw);
    }

    @Transactional
    public MessageResponse verifyEmail(TokenRequest req) {
        EmailVerificationToken t = verifyTokens.findByTokenHash(Texts.sha256Hex(req.token()))
                .filter(x -> x.isUsable(now()))
                .orElseThrow(() -> ApiException.badRequest("This verification link is invalid or has expired."));
        t.setUsedAt(now());
        User user = users.findById(t.getUserId()).orElseThrow(() -> ApiException.badRequest("This verification link is invalid or has expired."));
        if (user.getEmailVerifiedAt() == null) user.setEmailVerifiedAt(now());
        audit.log(AuditService.EMAIL_VERIFIED, user.getId(), user.getInstitutionId(), "user", user.getId());
        if (User.PENDING.equals(user.getApprovalStatus())) {
            users.findAll((root, q, cb) -> cb.and(cb.equal(root.get("institutionId"), user.getInstitutionId()),
                            cb.equal(root.get("role"), User.ROLE_ADMIN), cb.isTrue(root.get("active")), cb.isNull(root.get("deletedAt"))))
                    .forEach(admin -> mail.teacherAwaitingApproval(admin.getEmail(), user.getName()));
            return new MessageResponse("Email verified. An administrator must approve your teacher account before you can sign in.");
        }
        return new MessageResponse("Email verified. You can now sign in.");
    }

    @Transactional
    public MessageResponse resendVerification(EmailRequest req, HttpServletRequest request) {
        String email = Texts.normalizeEmail(req.email());
        if (rateLimiter.allow(Bucket.VERIFY_RESEND, email) && rateLimiter.allow(Bucket.VERIFY_RESEND, ipResolver.resolve(request))) {
            users.findByEmailIgnoreCase(email).filter(u -> !u.isEmailVerified() && !u.isDeleted()).ifPresent(this::sendVerification);
        }
        return new MessageResponse("If that account still needs verification, we sent a new link.");
    }

    // ------------------------------------------------------------------ password reset

    @Transactional
    public MessageResponse forgotPassword(EmailRequest req, HttpServletRequest request) {
        String email = Texts.normalizeEmail(req.email());
        if (rateLimiter.allow(Bucket.PASSWORD_RESET_IP, ipResolver.resolve(request)) && rateLimiter.allow(Bucket.PASSWORD_RESET_ACCOUNT, email)) {
            users.findByEmailIgnoreCase(email).filter(u -> u.isActive() && !u.isDeleted())
                    .ifPresent(u -> {
                        issueReset(u);
                        audit.log(AuditService.PASSWORD_RESET_REQUESTED, u.getId(), u.getInstitutionId(), "user", u.getId());
                    });
        }
        return new MessageResponse(FORGOT_MESSAGE);
    }

    /** Creates a fresh single-use reset token (older ones are invalidated) and emails it. */
    public void issueReset(User u) {
        resetTokens.invalidateAll(u.getId(), now());
        String raw = Texts.randomToken(32);
        PasswordResetToken t = new PasswordResetToken();
        t.setUserId(u.getId());
        t.setTokenHash(Texts.sha256Hex(raw));
        t.setCreatedAt(now());
        t.setExpiresAt(now().plus(RESET_TTL));
        resetTokens.save(t);
        mail.passwordReset(u.getEmail(), u.getName(), raw);
    }

    @Transactional
    public MessageResponse resetPassword(ResetPasswordRequest req) {
        PasswordResetToken t = resetTokens.findByTokenHash(Texts.sha256Hex(req.token()))
                .filter(x -> x.isUsable(now()))
                .orElseThrow(() -> ApiException.badRequest("This reset link is invalid or has expired."));
        User u = users.findById(t.getUserId()).filter(x -> !x.isDeleted()).orElseThrow(() -> ApiException.badRequest("This reset link is invalid or has expired."));
        String pw = passwordPolicy.problem(req.password(), u.getEmail());
        if (pw != null) throw ApiException.validation(pw, Map.of("password", pw));
        t.setUsedAt(now());
        u.setPasswordHash(passwordEncoder.encode(req.password()));
        u.setPasswordChangedAt(now());
        // Possession of the emailed link proves the address.
        if (u.getEmailVerifiedAt() == null) u.setEmailVerifiedAt(now());
        lockout.reset(u.getEmail());
        sessionService.revokeAll(u.getId(), null);
        audit.log(AuditService.PASSWORD_RESET_DONE, u.getId(), u.getInstitutionId(), "user", u.getId());
        return new MessageResponse("Your password was changed. You can now sign in.");
    }

    // ------------------------------------------------------------------ me

    @Transactional(readOnly = true)
    public UserResponse me(SessionUser me) {
        return toResponse(users.findById(me.id()).orElseThrow(() -> ApiException.unauthorized("Not authenticated")));
    }

    public UserResponse toResponse(User u) {
        String instName = institutions.findById(u.getInstitutionId()).map(Institution::getName).orElse(null);
        String avatar = u.getAvatarPath() != null ? "/api/profile/avatar?v=" + Texts.sha256Hex(u.getAvatarPath()).substring(0, 8) : null;
        return new UserResponse(u.getId(), u.getName(), u.getEmail(), u.getRole(), u.getInstitutionId(), instName, avatar,
                u.isTotpEnabled(), u.isEmailVerified(), u.getApprovalStatus());
    }
}
