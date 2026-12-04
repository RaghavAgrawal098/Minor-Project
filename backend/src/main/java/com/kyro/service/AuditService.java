package com.kyro.service;

import com.kyro.model.AuditLog;
import com.kyro.repository.AuditLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuditService {

    public static final String REGISTER = "auth.register.success";
    public static final String LOGIN_SUCCESS = "auth.login.success";
    public static final String LOGIN_FAILED = "auth.login.failure";
    public static final String LOGIN_BLOCKED_INACTIVE = "auth.login.blocked_inactive";
    public static final String LOGOUT = "auth.logout.success";
    public static final String ACCESS_DENIED = "auth.access_denied";
    public static final String ACCOUNT_CREATED_CLI = "user.created.cli";

    public static final String EXAM_CREATED = "exam.created";
    public static final String EXAM_UPDATED = "exam.updated";
    public static final String EXAM_PUBLISHED = "exam.published";
    public static final String EXAM_CLOSED = "exam.closed";
    public static final String EXAM_RESULTS_RELEASED = "exam.results_released";
    public static final String QUESTION_CREATED = "exam.question.created";
    public static final String QUESTION_UPDATED = "exam.question.updated";
    public static final String QUESTION_DELETED = "exam.question.deleted";
    public static final String QUESTIONS_IMPORTED_PDF = "exam.questions.imported_pdf";
    public static final String ATTEMPT_STARTED = "exam.attempt.started";
    public static final String ATTEMPT_SUBMITTED = "exam.attempt.submitted";
    public static final String ATTEMPT_AUTO_SUBMITTED = "exam.attempt.auto_submitted";

    public static final String CLASSROOM_CREATED = "classroom.created";
    public static final String CLASSROOM_CODE_REGENERATED = "classroom.code_regenerated";
    public static final String CLASSROOM_JOINED = "classroom.joined";
    public static final String CLASSROOM_STUDENT_ADDED = "classroom.student_added";
    public static final String CLASSROOM_STUDENT_REMOVED = "classroom.student_removed";
    public static final String CLASSROOM_ARCHIVED = "classroom.archived";
    public static final String CLASSROOM_REACTIVATED = "classroom.reactivated";
    public static final String CLASSROOM_STUDENTS_IMPORTED = "classroom.students_imported";

    private final AuditLogRepository auditLogRepository;

    @Transactional
    public AuditLog logAction(String action) {
        return logAction(action, null, true, null, null, null, null);
    }

    @Transactional
    public AuditLog logAction(String action, Long userId) {
        return logAction(action, userId, true, null, null, null, null);
    }

    @Transactional
    public AuditLog logAction(String action, Long userId, boolean commit) {
        return logAction(action, userId, commit, null, null, null, null);
    }

    @Transactional
    public AuditLog logAction(String action, Long userId, boolean commit,
                              Long institutionId, String subjectType, Long subjectId,
                              Map<String, Object> details) {
        String ipAddress = null;
        String userAgent = null;

        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            HttpServletRequest req = attrs.getRequest();
            ipAddress = req.getRemoteAddr();
            String ua = req.getHeader("User-Agent");
            if (ua != null) {
                userAgent = ua.length() > 512 ? ua.substring(0, 512) : ua;
            }
        }

        AuditLog entry = new AuditLog(action, userId, institutionId, subjectType, subjectId, ipAddress, userAgent, details);
        return auditLogRepository.save(entry);
    }
}
