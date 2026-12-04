package com.kyro.audit;

import com.kyro.common.Texts;
import com.kyro.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.HashMap;
import java.util.Map;

/** Append-only audit trail. Joins the caller's transaction so the audit row commits with the change it describes. */
@Service
@RequiredArgsConstructor
public class AuditService {

    // auth / accounts
    public static final String REGISTER = "auth.register";
    public static final String LOGIN_SUCCESS = "auth.login.success";
    public static final String LOGIN_FAILED = "auth.login.failure";
    public static final String LOGIN_LOCKED = "auth.login.locked";
    public static final String LOGOUT = "auth.logout";
    public static final String ACCESS_DENIED = "auth.access_denied";
    public static final String EMAIL_VERIFIED = "auth.email_verified";
    public static final String PASSWORD_RESET_REQUESTED = "auth.password_reset.requested";
    public static final String PASSWORD_RESET_DONE = "auth.password_reset.completed";
    public static final String PASSWORD_CHANGED = "auth.password_changed";
    public static final String TWO_FACTOR_ENABLED = "auth.2fa.enabled";
    public static final String TWO_FACTOR_DISABLED = "auth.2fa.disabled";
    public static final String SESSION_REVOKED = "auth.session_revoked";
    public static final String ACCOUNT_DELETED = "user.deleted";
    public static final String PROFILE_UPDATED = "user.profile_updated";
    // admin
    public static final String ADMIN_BOOTSTRAPPED = "admin.bootstrapped";
    public static final String USER_APPROVED = "admin.user.approved";
    public static final String USER_REJECTED = "admin.user.rejected";
    public static final String USER_ACTIVATED = "admin.user.activated";
    public static final String USER_DEACTIVATED = "admin.user.deactivated";
    public static final String USER_ROLE_CHANGED = "admin.user.role_changed";
    public static final String USER_FORCE_RESET = "admin.user.force_password_reset";
    public static final String INSTITUTION_CREATED = "admin.institution.created";
    public static final String INSTITUTION_UPDATED = "admin.institution.updated";
    public static final String INVITE_CODE_ROTATED = "admin.invite_code.rotated";
    public static final String INVITE_CODE_DISABLED = "admin.invite_code.disabled";
    public static final String AUDIT_EXPORTED = "admin.audit.exported";
    public static final String BIOMETRIC_DELETED = "biometric.deleted";
    // exams
    public static final String EXAM_CREATED = "exam.created";
    public static final String EXAM_UPDATED = "exam.updated";
    public static final String EXAM_DUPLICATED = "exam.duplicated";
    public static final String EXAM_DELETED = "exam.deleted";
    public static final String EXAM_ARCHIVED = "exam.archived";
    public static final String EXAM_PUBLISHED = "exam.published";
    public static final String EXAM_CLOSED = "exam.closed";
    public static final String EXAM_RESULTS_RELEASED = "exam.results_released";
    public static final String EXAM_REGRADED = "exam.regraded";
    public static final String EXAM_EXPORTED = "exam.results_exported";
    public static final String QUESTION_CREATED = "exam.question.created";
    public static final String QUESTION_UPDATED = "exam.question.updated";
    public static final String QUESTION_DELETED = "exam.question.deleted";
    public static final String QUESTIONS_REORDERED = "exam.questions.reordered";
    public static final String QUESTIONS_IMPORTED = "exam.questions.imported";
    public static final String ATTEMPT_STARTED = "exam.attempt.started";
    public static final String ATTEMPT_SUBMITTED = "exam.attempt.submitted";
    public static final String ATTEMPT_AUTO_SUBMITTED = "exam.attempt.auto_submitted";
    public static final String ATTEMPT_RESET = "exam.attempt.reset";
    public static final String ATTEMPT_INVALIDATED = "exam.attempt.invalidated";
    public static final String ACCOMMODATION_GRANTED = "exam.accommodation.granted";
    // classrooms
    public static final String CLASSROOM_CREATED = "classroom.created";
    public static final String CLASSROOM_UPDATED = "classroom.updated";
    public static final String CLASSROOM_CODE_REGENERATED = "classroom.code_regenerated";
    public static final String CLASSROOM_JOINED = "classroom.joined";
    public static final String CLASSROOM_STUDENT_ADDED = "classroom.student_added";
    public static final String CLASSROOM_STUDENT_REMOVED = "classroom.student_removed";
    public static final String CLASSROOM_ARCHIVED = "classroom.archived";
    public static final String CLASSROOM_REACTIVATED = "classroom.reactivated";
    public static final String CLASSROOM_STUDENTS_IMPORTED = "classroom.students_imported";
    public static final String ANNOUNCEMENT_POSTED = "classroom.announcement_posted";

    private final AuditLogRepository repository;
    private final ClientIpResolver ipResolver;

    @Transactional
    public AuditLog log(String action, Long actorUserId, Long institutionId, String subjectType, Long subjectId, Map<String, Object> details) {
        AuditLog entry = new AuditLog();
        entry.setAction(action);
        entry.setActorUserId(actorUserId);
        entry.setInstitutionId(institutionId);
        entry.setSubjectType(subjectType);
        entry.setSubjectId(subjectId);
        entry.setDetails(details != null ? new HashMap<>(details) : new HashMap<>());
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest req = attrs.getRequest();
            entry.setIpAddress(Texts.truncate(ipResolver.resolve(req), 45));
            entry.setUserAgent(Texts.truncate(req.getHeader("User-Agent"), 512));
        }
        return repository.save(entry);
    }

    public AuditLog log(String action, Long actorUserId, Long institutionId, String subjectType, Long subjectId) {
        return log(action, actorUserId, institutionId, subjectType, subjectId, null);
    }
}
