package com.kyro.admin;

import com.kyro.admin.dto.AdminDtos.*;
import com.kyro.audit.AuditLog;
import com.kyro.audit.AuditLogRepository;
import com.kyro.audit.AuditService;
import com.kyro.auth.AuthService;
import com.kyro.auth.User;
import com.kyro.auth.UserRepository;
import com.kyro.common.ApiException;
import com.kyro.common.PageResponse;
import com.kyro.common.Texts;
import com.kyro.notification.AccountMailer;
import com.kyro.proctoring.BiometricDataService;
import com.kyro.security.SessionService;
import com.kyro.security.SessionUser;
import com.kyro.storage.StorageService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.StringWriter;
import java.lang.management.ManagementFactory;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminService {

    static final int AUDIT_EXPORT_MAX = 50_000;

    private final UserRepository users;
    private final InstitutionRepository institutions;
    private final InviteCodeRepository inviteCodes;
    private final AuditLogRepository auditLogs;
    private final AuditService audit;
    private final SessionService sessions;
    private final AuthService authService;
    private final AccountMailer mail;
    private final BiometricDataService biometrics;
    private final StorageService storage;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    @Value("${spring.mail.host:}")
    private String mailHost;

    private OffsetDateTime now() { return OffsetDateTime.now(clock); }

    /** Users are only ever resolved inside the admin's own institution (cross-tenant ids are 404). */
    private User user(SessionUser me, Long id) {
        return users.findByIdAndInstitutionId(id, me.institutionId()).filter(u -> !u.isDeleted())
                .orElseThrow(() -> ApiException.notFound("User"));
    }

    private void notSelf(SessionUser me, User u) {
        if (u.getId().equals(me.id())) throw ApiException.badRequest("You cannot do this to your own account.");
    }

    private void keepOneAdmin(User u) {
        if (User.ROLE_ADMIN.equals(u.getRole()) && u.isActive()
                && users.countByInstitutionIdAndRoleAndActiveTrue(u.getInstitutionId(), User.ROLE_ADMIN) <= 1) {
            throw ApiException.conflict("An institution must keep at least one active administrator.");
        }
    }

    // ------------------------------------------------------------- users

    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> listUsers(SessionUser me, String role, String status, String q, Pageable pageable) {
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("institutionId"), me.institutionId()));
            p.add(cb.isNull(root.get("deletedAt")));
            if (role != null && !role.isBlank()) p.add(cb.equal(root.get("role"), role));
            if ("active".equals(status)) p.add(cb.isTrue(root.get("active")));
            if ("inactive".equals(status)) p.add(cb.isFalse(root.get("active")));
            if ("pending".equals(status)) p.add(cb.equal(root.get("approvalStatus"), User.PENDING));
            if ("unverified".equals(status)) p.add(cb.isNull(root.get("emailVerifiedAt")));
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase().replace("%", "\\%").replace("_", "\\_") + "%";
                p.add(cb.or(cb.like(cb.lower(root.get("name")), like), cb.like(cb.lower(root.get("email")), like)));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
        return PageResponse.of(users.findAll(spec, pageable), AdminService::toAdminUser);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> approvals(SessionUser me, Pageable pageable) {
        return listUsers(me, User.ROLE_TEACHER, "pending", null, pageable);
    }

    @Transactional
    public AdminUserResponse approve(SessionUser me, Long id) {
        User u = user(me, id);
        if (!User.PENDING.equals(u.getApprovalStatus()) && !User.REJECTED.equals(u.getApprovalStatus())) {
            throw ApiException.badRequest("This account is not waiting for approval.");
        }
        u.setApprovalStatus(User.APPROVED);
        audit.log(AuditService.USER_APPROVED, me.id(), me.institutionId(), "user", u.getId());
        mail.accountApproved(u.getEmail(), u.getName());
        return toAdminUser(u);
    }

    @Transactional
    public AdminUserResponse reject(SessionUser me, Long id, String reason) {
        User u = user(me, id);
        if (!User.PENDING.equals(u.getApprovalStatus())) throw ApiException.badRequest("This account is not waiting for approval.");
        u.setApprovalStatus(User.REJECTED);
        sessions.revokeAll(u.getId(), null);
        audit.log(AuditService.USER_REJECTED, me.id(), me.institutionId(), "user", u.getId(), reason != null ? Map.of("reason", reason) : null);
        mail.accountRejected(u.getEmail(), u.getName());
        return toAdminUser(u);
    }

    @Transactional
    public AdminUserResponse setActive(SessionUser me, Long id, boolean active) {
        User u = user(me, id);
        notSelf(me, u);
        if (!active) keepOneAdmin(u);
        u.setActive(active);
        if (!active) sessions.revokeAll(u.getId(), null);
        audit.log(active ? AuditService.USER_ACTIVATED : AuditService.USER_DEACTIVATED, me.id(), me.institutionId(), "user", u.getId());
        return toAdminUser(u);
    }

    @Transactional
    public AdminUserResponse changeRole(SessionUser me, Long id, String role) {
        User u = user(me, id);
        notSelf(me, u);
        if (role.equals(u.getRole())) return toAdminUser(u);
        if (!User.ROLE_ADMIN.equals(role)) keepOneAdmin(u);
        String old = u.getRole();
        u.setRole(role);
        u.setApprovalStatus(User.APPROVED);
        sessions.revokeAll(u.getId(), null); // the role lives in the session principal
        audit.log(AuditService.USER_ROLE_CHANGED, me.id(), me.institutionId(), "user", u.getId(), Map.of("from", old, "to", role));
        return toAdminUser(u);
    }

    /** Invalidates the current password, signs the user out everywhere and emails a reset link. */
    @Transactional
    public AdminUserResponse forcePasswordReset(SessionUser me, Long id) {
        User u = user(me, id);
        u.setPasswordHash(passwordEncoder.encode(Texts.randomToken(24)));
        sessions.revokeAll(u.getId(), null);
        authService.issueReset(u);
        audit.log(AuditService.USER_FORCE_RESET, me.id(), me.institutionId(), "user", u.getId());
        return toAdminUser(u);
    }

    @Transactional
    public BiometricDeleteResponse deleteBiometrics(SessionUser me, Long id) {
        User u = user(me, id);
        int n = biometrics.deleteAllForUser(u.getId());
        audit.log(AuditService.BIOMETRIC_DELETED, me.id(), me.institutionId(), "user", u.getId(), Map.of("items", n, "by", "admin"));
        return new BiometricDeleteResponse(u.getId(), n);
    }

    // ------------------------------------------------------------- institution

    @Transactional(readOnly = true)
    public InstitutionResponse institution(SessionUser me) {
        return toInstitution(institutions.findById(me.institutionId()).orElseThrow(() -> ApiException.notFound("Institution")));
    }

    @Transactional
    public InstitutionResponse updateInstitution(SessionUser me, InstitutionUpdateRequest req) {
        Institution i = institutions.findById(me.institutionId()).orElseThrow(() -> ApiException.notFound("Institution"));
        i.setName(req.name().trim());
        i.setContactEmail(Texts.trimToNull(req.contactEmail()));
        if (req.timezone() != null) {
            try {
                ZoneId.of(req.timezone());
            } catch (Exception e) {
                throw ApiException.validation("Unknown time zone.", Map.of("timezone", "Unknown time zone."));
            }
            i.setTimezone(req.timezone());
        }
        if (req.dataRetentionDays() != null) i.setDataRetentionDays(req.dataRetentionDays());
        if (req.proctoringDefaults() != null) i.setProctoringDefaults(ProctoringPolicy.sanitize(req.proctoringDefaults()));
        i.setUpdatedAt(now());
        audit.log(AuditService.INSTITUTION_UPDATED, me.id(), me.institutionId(), "institution", i.getId());
        return toInstitution(i);
    }

    /**
     * Onboards another tenant: creates the institution and its first admin, who receives a "set your password" link.
     * The creating admin gets no access to the new institution.
     */
    @Transactional
    public CreateInstitutionResponse createInstitution(SessionUser me, CreateInstitutionRequest req) {
        String email = Texts.normalizeEmail(req.adminEmail());
        if (users.findByEmailIgnoreCase(email).isPresent()) throw ApiException.conflict("That email already has an account.");
        Institution i = institutions.save(new Institution(req.name().trim()));
        User admin = new User(i.getId(), req.adminName().trim(), email, User.ROLE_ADMIN);
        admin.setPasswordHash(passwordEncoder.encode(Texts.randomToken(24)));
        admin = users.save(admin);
        authService.issueReset(admin);
        audit.log(AuditService.INSTITUTION_CREATED, me.id(), me.institutionId(), "institution", i.getId(), Map.of("admin_user_id", admin.getId()));
        return new CreateInstitutionResponse(i.getId(), admin.getId(), "Institution created. The new admin was emailed a link to set a password.");
    }

    // ------------------------------------------------------------- invite codes

    @Transactional(readOnly = true)
    public List<InviteCodeResponse> inviteCodes(SessionUser me) {
        return inviteCodes.findByInstitutionIdOrderByCreatedAtDesc(me.institutionId()).stream().map(AdminService::toInvite).toList();
    }

    /** Deactivates the current code(s) for the role and issues a fresh one. */
    @Transactional
    public InviteCodeResponse rotateInvite(SessionUser me, RotateInviteRequest req) {
        inviteCodes.findByInstitutionIdAndRoleAndActiveTrue(me.institutionId(), req.role()).forEach(c -> c.setActive(false));
        InviteCode c = new InviteCode();
        c.setInstitutionId(me.institutionId());
        c.setRole(req.role());
        String code;
        do {
            code = (User.ROLE_TEACHER.equals(req.role()) ? "T-" : "S-") + Texts.randomCode(10);
        } while (inviteCodes.existsByCode(code));
        c.setCode(code);
        c.setMaxUses(req.maxUses());
        c.setExpiresAt(req.expiresInDays() != null ? now().plusDays(req.expiresInDays()) : null);
        c.setCreatedBy(me.id());
        c.setCreatedAt(now());
        c = inviteCodes.save(c);
        audit.log(AuditService.INVITE_CODE_ROTATED, me.id(), me.institutionId(), "invite_code", c.getId(), Map.of("role", req.role()));
        return toInvite(c);
    }

    @Transactional
    public InviteCodeResponse disableInvite(SessionUser me, Long id) {
        InviteCode c = inviteCodes.findByIdAndInstitutionId(id, me.institutionId()).orElseThrow(() -> ApiException.notFound("Invite code"));
        c.setActive(false);
        audit.log(AuditService.INVITE_CODE_DISABLED, me.id(), me.institutionId(), "invite_code", c.getId());
        return toInvite(c);
    }

    // ------------------------------------------------------------- audit log

    private Specification<AuditLog> auditSpec(SessionUser me, String action, Long actorId, String subjectType, Long subjectId,
                                             OffsetDateTime from, OffsetDateTime to) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("institutionId"), me.institutionId()));
            if (action != null && !action.isBlank()) p.add(cb.like(root.get("action"), action.trim().replace("%", "") + "%"));
            if (actorId != null) p.add(cb.equal(root.get("actorUserId"), actorId));
            if (subjectType != null && !subjectType.isBlank()) p.add(cb.equal(root.get("subjectType"), subjectType));
            if (subjectId != null) p.add(cb.equal(root.get("subjectId"), subjectId));
            if (from != null) p.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            if (to != null) p.add(cb.lessThan(root.get("createdAt"), to));
            return cb.and(p.toArray(new Predicate[0]));
        };
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> auditLogs(SessionUser me, String action, Long actorId, String subjectType, Long subjectId,
                                                    OffsetDateTime from, OffsetDateTime to, Pageable pageable) {
        Page<AuditLog> page = auditLogs.findAll(auditSpec(me, action, actorId, subjectType, subjectId, from, to), pageable);
        Map<Long, String> emails = actorEmails(page.getContent());
        return PageResponse.of(page, a -> toAudit(a, emails));
    }

    @Transactional
    public String exportAuditCsv(SessionUser me, String action, Long actorId, String subjectType, Long subjectId, OffsetDateTime from, OffsetDateTime to) {
        List<AuditLog> rows = auditLogs.findAll(auditSpec(me, action, actorId, subjectType, subjectId, from, to),
                org.springframework.data.domain.PageRequest.of(0, AUDIT_EXPORT_MAX, Sort.by(Sort.Direction.DESC, "createdAt"))).getContent();
        Map<Long, String> emails = actorEmails(rows);
        StringWriter out = new StringWriter();
        try (CSVPrinter csv = new CSVPrinter(out, CSVFormat.DEFAULT.builder()
                .setHeader("id", "created_at", "action", "actor_user_id", "actor_email", "subject_type", "subject_id", "ip_address", "details").build())) {
            for (AuditLog a : rows) {
                csv.printRecord(a.getId(), a.getCreatedAt(), a.getAction(), a.getActorUserId(), emails.get(a.getActorUserId()),
                        a.getSubjectType(), a.getSubjectId(), a.getIpAddress(), a.getDetails());
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        audit.log(AuditService.AUDIT_EXPORTED, me.id(), me.institutionId(), "audit_log", null, Map.of("rows", rows.size()));
        return out.toString();
    }

    private Map<Long, String> actorEmails(Collection<AuditLog> logs) {
        Set<Long> ids = logs.stream().map(AuditLog::getActorUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) return Map.of();
        return users.findAllById(ids).stream().collect(Collectors.toMap(User::getId, User::getEmail));
    }

    // ------------------------------------------------------------- system health

    @Transactional(readOnly = true)
    public SystemHealthResponse health(SessionUser me) {
        String db = "up";
        String flyway = null;
        long activeSessions = 0;
        try {
            flyway = jdbc.queryForObject("select version from flyway_schema_history where success order by installed_rank desc limit 1", String.class);
            activeSessions = Optional.ofNullable(jdbc.queryForObject("select count(*) from spring_session where expiry_time > ?", Long.class, clock.millis())).orElse(0L);
        } catch (Exception e) {
            db = "down";
        }
        Runtime rt = Runtime.getRuntime();
        long userCount = users.count((root, q, cb) -> cb.and(cb.equal(root.get("institutionId"), me.institutionId()), cb.isNull(root.get("deletedAt"))));
        long pending = users.count((root, q, cb) -> cb.and(cb.equal(root.get("institutionId"), me.institutionId()),
                cb.equal(root.get("approvalStatus"), User.PENDING)));
        return new SystemHealthResponse("down".equals(db) ? "degraded" : "ok", db, flyway, activeSessions, userCount, pending,
                ManagementFactory.getRuntimeMXBean().getUptime() / 1000, (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024),
                rt.maxMemory() / (1024 * 1024), mailHost != null && !mailHost.isBlank(), storage.isConfigured(), System.getProperty("java.version"));
    }

    // ------------------------------------------------------------- mapping

    static AdminUserResponse toAdminUser(User u) {
        return new AdminUserResponse(u.getId(), u.getName(), u.getEmail(), u.getRole(), u.isActive(), u.getApprovalStatus(),
                u.isEmailVerified(), u.isTotpEnabled(), u.getCreatedAt(), u.getLastLoginAt());
    }

    static InstitutionResponse toInstitution(Institution i) {
        return new InstitutionResponse(i.getId(), i.getName(), i.getContactEmail(), i.getTimezone(), i.getDataRetentionDays(),
                i.getProctoringDefaults(), i.getCreatedAt());
    }

    static InviteCodeResponse toInvite(InviteCode c) {
        return new InviteCodeResponse(c.getId(), c.getRole(), c.getCode(), c.isActive(), c.getMaxUses(), c.getUseCount(), c.getExpiresAt(), c.getCreatedAt());
    }

    static AuditLogResponse toAudit(AuditLog a, Map<Long, String> emails) {
        return new AuditLogResponse(a.getId(), a.getCreatedAt(), a.getAction(), a.getActorUserId(), emails.get(a.getActorUserId()),
                a.getSubjectType(), a.getSubjectId(), a.getIpAddress(), a.getDetails());
    }
}
